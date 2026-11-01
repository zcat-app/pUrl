package crypto.crab.app.purl.ui.web;

import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.util.Arrays;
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
 * Cycle 7 (last cycle) discriminating checks for the cycle 6 findings, run first against the cycle 6 source (negative controls: the failures
 * they report ARE the reproductions) and unchanged against the cycle 7 source. Host only: Robolectric NATIVE graphics (real Minikin and the real
 * framework Editor/ScrollView Java), never a device, IME, TalkBack, real handle or provider observation. The {@code diagnostic*} methods only PRINT measurements
 * (they assert nothing); every other method asserts. {@code theHarness*} methods run the same gesture on an ordinary TextView as the negative control of the oracle.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ViewerCycle7HostTest {
    private static Application app() { return ApplicationProvider.getApplicationContext(); }

    // ---- fixtures ---------------------------------------------------------------------------------------------------------------------

    static String repeat(String unit, int chars) { final StringBuilder b = new StringBuilder(); while (b.length() < chars) b.append(unit); return b.toString(); }

    private static TextView plain(int sp) {
        final TextView view = new TextView(app());
        view.setLayoutParams(new android.view.ViewGroup.LayoutParams(-1, -2));
        view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTypeface(android.graphics.Typeface.MONOSPACE);
        view.setTextDirection(View.TEXT_DIRECTION_LTR);
        return view;
    }

    private static ViewerUrlTextView owner(int sp, boolean zorro, ViewerUrlBreaks.Kind kind) { return owner(sp, zorro, kind, true); }

    private static ViewerUrlTextView owner(int sp, boolean zorro, ViewerUrlBreaks.Kind kind, boolean unbounded) {
        final ViewerUrlTextView view = new ViewerUrlTextView(app());
        view.setLayoutParams(new android.view.ViewGroup.LayoutParams(-1, -2));
        view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTypeface(android.graphics.Typeface.MONOSPACE);
        view.setTextIsSelectable(true);
        view.setSkinForTest(zorro);
        view.setKind(kind);
        if (unbounded) view.unbounded();
        return view;
    }

    private static void lay(TextView view, int dp) {
        view.measure(View.MeasureSpec.makeMeasureSpec(Math.round(dp * view.getResources().getDisplayMetrics().density), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        view.layout(0, 0, view.getMeasuredWidth(), view.getMeasuredHeight());
    }

    private static long median(long[] v) { Arrays.sort(v); return v[v.length / 2]; }

    private static long ms(long from) { return (System.nanoTime() - from) / 1_000_000; }

    // ---- F1: complex-script cost ------------------------------------------------------------------------------------------------------

    private static long plainMs(String value) { final TextView view = plain(13); final long t = System.nanoTime(); view.setText(value); lay(view, 300); return ms(t); }

    /** What a header pays when its address changes: the header field, then its mirror in Details (two owners), each text-set and laid out. */
    private static long ownerMs(String value, boolean zorro, int[] spans) {
        final ViewerUrlTextView a = owner(13, zorro, ViewerUrlBreaks.Kind.URL), b = owner(13, zorro, ViewerUrlBreaks.Kind.URL);
        final long t = System.nanoTime();
        a.setText(value); lay(a, 300); b.setText(value); lay(b, 300);
        final long took = ms(t);
        spans[0] = a.unitSpans(); spans[1] = a.getLineCount();
        assertEquals(value, a.getText().toString());
        return took;
    }

    @Test public void aLongUnbrokenComplexScriptTokenCostsAboutWhatOrdinaryWrappingCosts() {
        final String[] names = {"devanagari", "thai", "arabic-marks", "hebrew-niqqud", "myanmar", "khmer"};
        final String[] units = {"नमस्ते", "สวัสดีครับผม", "مَرْحَبًا", "שָׁלוֹם", "မြန်မာစာ", "ខ្មែរភាសា"};
        final int[][] sizes = {{16_386, 60_000}, {16_386, 68_000}, {16_386}, {16_386}, {16_386}, {16_386}};
        final StringBuilder report = new StringBuilder();
        for (int s = 0; s < names.length; s++) for (int size : sizes[s]) {
            final String value = "https://example.invalid/" + repeat(units[s], size);
            final int[] spans = new int[2];
            plainMs(value); ownerMs(value, true, spans); // warm-up
            final long plain = median(new long[] {plainMs(value), plainMs(value), plainMs(value)});
            final long own = median(new long[] {ownerMs(value, true, spans), ownerMs(value, true, spans), ownerMs(value, true, spans)});
            report.append(String.format("COST7 %-14s chars=%6d unitSpans=%6d lines=%5d plain(1 view)=%5dms owner(header+mirror)=%5dms ratio-per-view=%.2f%n", names[s], value.length(), spans[0], spans[1], plain, own, own / 2.0 / Math.max(1, plain)));
            assertTrue(names[s] + " " + size + ": header+mirror " + own + " ms stays within 2 views of plain " + plain + " ms x1.5 + 150 ms", own <= plain * 3 + 150);
        }
        System.out.println(report);
    }

    // ---- F7: accessibility character rectangles, inactive state ----------------------------------------------------------------------------

    static RectF[] rects(TextView view) {
        if (!view.isAttachedToWindow()) throw new AssertionError("attach the view first");
        final AccessibilityNodeInfo info = new AccessibilityNodeInfo(view);
        final Bundle args = new Bundle();
        final int n = Math.min(view.getText().length(), 19_000);
        args.putInt(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_START_INDEX, 0);
        args.putInt(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_LENGTH, n);
        view.addExtraDataToAccessibilityNodeInfo(info, AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY, args);
        final RectF[] screen = info.getExtras().getParcelableArray(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY, RectF.class);
        final int[] at = new int[2];
        view.getLocationOnScreen(at);
        for (RectF r : screen) if (r != null) r.offset(-at[0], -at[1]); // relative to the view, so two views at different places compare
        return screen;
    }

    // a tall window: the framework clips each character rectangle to the visible part of the view, which would make two identical views differ
    @Config(sdk = 36, application = Application.class, qualifiers = "w800dp-h12000dp")
    @Test public void inactiveAccessibilityCharacterRectanglesMatchOrdinaryTextOnEveryLineBothAgree() {
        final String[][] fixtures = {
                {"devanagari", repeat("नमस्ते", 400)},
                {"devanagari-conjunct", repeat("क्षत्रिय", 300)},
                {"thai", repeat("สวัสดีครับผม", 300)},
                {"arabic-marks", repeat("مَرْحَبًا", 300)},
                {"latin-combining", repeat("éä", 300)},
                {"zwj-emoji", repeat("👨‍👩‍👧", 120)},
                {"mixed-url", "https://example.invalid/" + repeat("नमस्ते", 120) + "?q=" + repeat("é́x", 40)}};
        final StringBuilder report = new StringBuilder();
        int compared = 0, mismatched = 0, linesSame = 0, lines = 0;
        final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
        final android.widget.LinearLayout column = new android.widget.LinearLayout(controller.get());
        column.setOrientation(android.widget.LinearLayout.VERTICAL);
        controller.get().setContentView(column);
        controller.visible();
        try {
        for (boolean zorro : new boolean[] {false, true}) for (String[] fixture : fixtures) for (int dp : new int[] {100, 150, 200}) {
            column.removeAllViews();
            final TextView control = plain(13);
            final ViewerUrlTextView own = owner(13, zorro, ViewerUrlBreaks.Kind.URL);
            final int w = Math.round(dp * controller.get().getResources().getDisplayMetrics().density);
            control.setText(fixture[1]); own.setText(fixture[1]);
            column.addView(control, new android.widget.LinearLayout.LayoutParams(w, -2)); column.addView(own, new android.widget.LinearLayout.LayoutParams(w, -2));
            ShadowLooper.idleMainLooper();
            assertTrue(own.isAttachedToWindow() && own.getLayout() != null && control.getLayout() != null);
            assertEquals(fixture[1], own.getText().toString());
            final RectF[] a = rects(control), b = rects(own);
            final TextView twin = plain(13); twin.setText(fixture[1]); column.addView(twin, new android.widget.LinearLayout.LayoutParams(w, -2)); ShadowLooper.idleMainLooper();
            final RectF[] c = rects(twin);
            for (int i = 0; i < a.length; i++) if (a[i] != null && c[i] != null) assertTrue("NEGATIVE CONTROL: two ordinary views agree on char " + i + " (" + a[i] + " vs " + c[i] + ")", a[i].equals(c[i]) || Math.abs(a[i].left - c[i].left) + Math.abs(a[i].top - c[i].top) + Math.abs(a[i].right - c[i].right) + Math.abs(a[i].bottom - c[i].bottom) < 0.5f);
            assertEquals(a.length, b.length);
            double worst = 0; int worstAt = -1; int diff = 0;
            for (int line = 0; line < own.getLineCount(); line++) {
                lines++;
                final int s = own.getLayout().getLineStart(line), e = own.getLayout().getLineEnd(line);
                final boolean same = line < control.getLineCount() && control.getLayout().getLineStart(line) == s && control.getLayout().getLineEnd(line) == e;
                if (!same) continue;
                linesSame++;
                for (int i = s; i < Math.min(e, a.length); i++) {
                    if (a[i] == null || b[i] == null) continue;
                    final double d = Math.max(Math.max(Math.abs(a[i].left - b[i].left), Math.abs(a[i].right - b[i].right)), Math.max(Math.abs(a[i].top - b[i].top), Math.abs(a[i].bottom - b[i].bottom)));
                    compared++;
                    if (d > 1.0) { mismatched++; diff++; }
                    if (d > worst) { worst = d; worstAt = i; }
                }
            }
            report.append(String.format("A11YRECT7 %s %-19s %3ddp lines owner/plain=%d/%d worst=%.1fpx@%d off(>1px)=%d%n", zorro ? "E" : "B", fixture[0], dp, own.getLineCount(), control.getLineCount(), worst, worstAt, diff));
        }
        } finally { controller.pause().stop().destroy(); }
        System.out.println(report);
        System.out.println("A11YRECT7 TOTAL compared=" + compared + " off>1px=" + mismatched + " identicalLines=" + linesSame + "/" + lines);
        assertTrue("some lines must be comparable (" + linesSame + ")", linesSame > 0 && compared > 1000);
        assertEquals("every character rectangle of a line the owner lays out like ordinary text equals the ordinary rectangle within 1 px (inside clusters too)", 0, mismatched);
    }

    @Test public void diagnosticMetrics() {
        final StringBuilder b = new StringBuilder();
        for (String text : new String[] {"abc", "שלום", "مرحبا", "نمسته", "สวัสดี", "नमस्ते", "ab שלום", "https://example.invalid/שלום-עולם"}) {
            final TextView v = plain(13); v.setText(text); lay(v, 900);
            final android.text.TextPaint tp = new android.text.TextPaint(v.getPaint());
            final android.text.StaticLayout pad = android.text.StaticLayout.Builder.obtain(text, 0, text.length(), tp, 1 << 20).setIncludePad(true).build();
            final android.graphics.Paint.FontMetricsInt fm = new android.graphics.Paint.FontMetricsInt();
            tp.getFontMetricsInt(text, 0, text.length(), 0, text.length(), false, fm);
            b.append(String.format("DIAGM %-34s plainView h=%d base=%d | pad-layout h=%d base=%d asc=%d desc=%d topPad=%d botPad=%d | getFontMetricsInt(text) top=%d asc=%d desc=%d bot=%d%n", text, v.getHeight(), v.getLayout().getLineBaseline(0), pad.getHeight(), pad.getLineBaseline(0), pad.getLineAscent(0), pad.getLineDescent(0), pad.getTopPadding(), pad.getBottomPadding(), fm.top, fm.ascent, fm.descent, fm.bottom));
        }
        System.out.println(b);
    }

    @Config(sdk = 36, application = Application.class, qualifiers = "w800dp-h12000dp")
    @Test public void diagnosticArabicLineEnd() {
        final String value = repeat("مَرْحَبًا", 300);
        final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
        final android.widget.LinearLayout column = new android.widget.LinearLayout(controller.get());
        column.setOrientation(android.widget.LinearLayout.VERTICAL);
        controller.get().setContentView(column);
        controller.visible();
        try {
            final TextView control = plain(13); control.setText(value);
            final ViewerUrlTextView own = owner(13, false, ViewerUrlBreaks.Kind.URL); own.setText(value);
            final int w = Math.round(100 * controller.get().getResources().getDisplayMetrics().density);
            column.addView(control, new android.widget.LinearLayout.LayoutParams(w, -2)); column.addView(own, new android.widget.LinearLayout.LayoutParams(w, -2));
            ShadowLooper.idleMainLooper();
            final RectF[] a = rects(control), b = rects(own);
            final StringBuilder sb = new StringBuilder();
            final int line = own.getLayout().getLineForOffset(303);
            sb.append("DIAGA line ").append(line).append(" owner ").append(own.getLayout().getLineStart(line)).append('-').append(own.getLayout().getLineEnd(line)).append(" plain ").append(control.getLayout().getLineStart(line)).append('-').append(control.getLayout().getLineEnd(line)).append('\n');
            for (int i = 296; i < Math.min(306, a.length); i++) sb.append(String.format("DIAGA i=%d plain=%s owner=%s%n", i, a[i], b[i]));
            System.out.println(sb);
        } finally { controller.pause().stop().destroy(); }
    }

    @Test public void diagnosticLineHeights() {
        final StringBuilder b = new StringBuilder();
        for (String[] f : new String[][] {{"latin-combining", repeat("e\u0301a\u0308", 300)}, {"zwj", repeat("\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67", 120)}, {"devanagari", repeat("नमस्ते", 400)}, {"arabic", repeat("مَرْحَبًا", 300)}}) {
            final TextView c = plain(13); c.setText(f[1]); lay(c, 150);
            final ViewerUrlTextView o = owner(13, true, ViewerUrlBreaks.Kind.URL); o.setText(f[1]); lay(o, 150);
            final StringBuilder lc = new StringBuilder(), lo = new StringBuilder();
            for (int i = 0; i < Math.min(6, c.getLineCount()); i++) lc.append(c.getLayout().getLineBottom(i) - c.getLayout().getLineTop(i)).append(',');
            for (int i = 0; i < Math.min(6, o.getLineCount()); i++) lo.append(o.getLayout().getLineBottom(i) - o.getLayout().getLineTop(i)).append(',');
            b.append(String.format("DIAGH %-16s lines plain=%d owner=%d heights plain=%s owner=%s%n", f[0], c.getLineCount(), o.getLineCount(), lc, lo));
        }
        System.out.println(b);
    }

    @Test public void diagnosticCaretPositionsInsideAFillUnit() {
        final String value = repeat("नमस्ते", 400);
        final TextView control = plain(13); control.setText(value); lay(control, 150);
        final ViewerUrlTextView own = owner(13, true, ViewerUrlBreaks.Kind.URL); own.setText(value); lay(own, 150);
        final StringBuilder b = new StringBuilder("DIAG7 line0 plain=" + control.getLayout().getLineEnd(0) + " owner=" + own.getLayout().getLineEnd(0) + "\n");
        for (int i = 0; i <= 14; i++) b.append(String.format("DIAG7 off %2d plain=%.1f owner=%.1f%n", i, control.getLayout().getPrimaryHorizontal(i), own.getLayout().getPrimaryHorizontal(i)));
        System.out.println(b);
    }

    // ---- F7: right-to-left raw URLs and file labels -------------------------------------------------------------------------------------

    private static int[] ink(TextView view) {
        final Bitmap bitmap = Bitmap.createBitmap(Math.max(1, view.getWidth()), Math.max(1, view.getHeight()), Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(0xFFFFFFFF);
        view.setTextColor(0xFF000000);
        view.draw(new Canvas(bitmap));
        final int[] px = new int[bitmap.getWidth() * bitmap.getHeight()];
        bitmap.getPixels(px, 0, bitmap.getWidth(), 0, 0, bitmap.getWidth(), bitmap.getHeight());
        return px;
    }

    @Test public void rightToLeftAddressesAndFileLabelsKeepTheOrderAndInkOfOrdinaryText() {
        final Object[][] fixtures = {
                {"hebrew-path", ViewerUrlBreaks.Kind.URL, "https://example.invalid/שלום-עולם_קובץ.pdf?q=בדיקה"},
                {"hebrew-host", ViewerUrlBreaks.Kind.HOST, "שלום.עולם.example"},
                {"arabic-file", ViewerUrlBreaks.Kind.FILE, "تقرير-سنوي_٢٠٢٦.pdf"},
                {"arabic-url", ViewerUrlBreaks.Kind.URL, "https://مثال.إختبار/ملف-عربي?q=قيمة&x=1"},
                {"mixed-file", ViewerUrlBreaks.Kind.FILE, "report-דוח_2026-final.mht"}};
        final StringBuilder report = new StringBuilder();
        int bad = 0;
        for (boolean zorro : new boolean[] {false, true}) for (Object[] f : fixtures) {
            final String value = (String) f[2];
            final TextView control = plain(13);
            control.setText(value); lay(control, 900);
            final ViewerUrlTextView own = owner(13, zorro, (ViewerUrlBreaks.Kind) f[1]);
            own.setText(value); lay(own, 900);
            assertEquals(value, own.getText().toString());
            assertEquals("one line each at 900dp", 1, control.getLineCount() + own.getLineCount() - 1);
            int offsets = 0; double worstX = 0;
            for (int i = 0; i <= value.length(); i++) { offsets++; worstX = Math.max(worstX, Math.abs(control.getLayout().getPrimaryHorizontal(i) - own.getLayout().getPrimaryHorizontal(i))); }
            final int[] a = ink(control), b = ink(own);
            if (!zorro) try {
                final java.io.File dir = new java.io.File("/tmp/p054c7"); dir.mkdirs();
                for (int k = 0; k < 2; k++) { final TextView tv = k == 0 ? control : own; final Bitmap bm = Bitmap.createBitmap(Math.max(1, tv.getWidth()), Math.max(1, tv.getHeight()), Bitmap.Config.ARGB_8888); bm.eraseColor(0xFFFFFFFF); tv.draw(new Canvas(bm)); try (java.io.FileOutputStream out = new java.io.FileOutputStream(new java.io.File(dir, f[0] + (k == 0 ? "-plain" : "-owner") + ".png"))) { bm.compress(Bitmap.CompressFormat.PNG, 100, out); } }
            } catch (java.io.IOException failure) { throw new AssertionError(failure); }
            int differing = 0, inked = 0;
            for (int i = 0; i < Math.min(a.length, b.length); i++) { if (a[i] != 0xFFFFFFFF) inked++; if (a[i] != b[i]) differing++; }
            report.append(String.format("RTL7-GEOM %s %-12s plain h=%d lineTop/Bottom=%d/%d baseline=%d | owner h=%d %d/%d baseline=%d%n", zorro ? "E" : "B", f[0], control.getHeight(), control.getLayout().getLineTop(0), control.getLayout().getLineBottom(0), control.getLayout().getLineBaseline(0), own.getHeight(), own.getLayout().getLineTop(0), own.getLayout().getLineBottom(0), own.getLayout().getLineBaseline(0)));
            report.append(String.format("RTL7 %s %-12s spans=%d offsets=%d worstCaretX=%.1fpx inkPlain=%d differingPixels=%d (%.1f%%)%n", zorro ? "E" : "B", f[0], own.unitSpans(), offsets, worstX, inked, differing, 100.0 * differing / Math.max(1, inked)));
            if (worstX > 2 || differing > inked / 50) bad++;
        }
        System.out.println(report);
        assertEquals("caret positions and ink of right-to-left labels equal ordinary text:\n" + report, 0, bad);
    }

    // ---- gestures (F2) -----------------------------------------------------------------------------------------------------------------

    private static final String LONG = ActualViewerSceneHostTest.LONG_URL;

    private static <T extends TextView> T attach(ActivityController<Activity> controller, T field, int widthDp, String value) {
        final Activity activity = controller.get();
        final FrameLayout frame = new FrameLayout(activity);
        field.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
        field.setTypeface(android.graphics.Typeface.MONOSPACE);
        field.setTextIsSelectable(true);
        field.setFocusable(true); field.setFocusableInTouchMode(true);
        field.setText(value);
        frame.addView(field, new FrameLayout.LayoutParams(Math.round(widthDp * activity.getResources().getDisplayMetrics().density), -2));
        activity.setContentView(frame);
        controller.visible();
        ShadowLooper.idleMainLooper();
        return field;
    }

    private static void scrollToLineOf(TextView f, int offset) {
        final int line = f.getLayout().getLineForOffset(offset);
        final int overflow = Math.max(0, f.getLayout().getHeight() + f.getTotalPaddingTop() + f.getTotalPaddingBottom() - f.getHeight());
        f.scrollTo(0, Math.max(0, Math.min(overflow, f.getLayout().getLineTop(line) - f.getHeight() / 3)));
    }

    private static int overflowOf(TextView f) { return Math.max(0, f.getLayout().getHeight() + f.getTotalPaddingTop() + f.getTotalPaddingBottom() - f.getHeight()); }

    private static float[] centreOf(TextView f, int offset) {
        final android.text.Layout l = f.getLayout();
        final int line = l.getLineForOffset(offset);
        return new float[] {(l.getPrimaryHorizontal(offset) + l.getPrimaryHorizontal(offset + 1)) / 2f + f.getTotalPaddingLeft() - f.getScrollX(), (l.getLineTop(line) + l.getLineBottom(line)) / 2f + f.getTotalPaddingTop() - f.getScrollY()};
    }

    private static void send(View view, int action, long down, float x, float y) {
        final MotionEvent event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0);
        // (no touch-screen source: Robolectric has no Surface for the framework's magnifier, which a touch-screen drag would create)
        try { view.dispatchTouchEvent(event); } finally { event.recycle(); }
    }

    private static String selected(TextView f) { return f.getText().subSequence(Math.max(0, Math.min(f.getSelectionStart(), f.getSelectionEnd())), Math.max(0, Math.max(f.getSelectionStart(), f.getSelectionEnd()))).toString(); }

    private static String shape(TextView f) { final StringBuilder b = new StringBuilder(); for (int i = 0; i < f.getLineCount(); i++) b.append(f.getLayout().getLineStart(i)).append('-').append(f.getLayout().getLineEnd(i)).append(' '); return b.toString(); }

    private static final class Outcome { String afterPress = "", afterJitter = "", afterMove = "", afterUp = ""; int scrollBefore, scrollAfterPress, pressLineTop, pressLineBottom; float pressY, pressX, wordLeft, wordRight; boolean selecting; String shapeAfterPress = "", shapeAfterUp = ""; }

    /** DOWN on the middle of {@code word}, hold past the long-press deadline, then a jitter inside the touch slop, a deliberate move to the right, UP (or CANCEL). */
    private static Outcome gesture(TextView f, String value, String word, boolean cancel) {
        final int at = value.indexOf(word);
        scrollToLineOf(f, at);
        final float[] p = centreOf(f, at + word.length() / 2);
        final Outcome o = new Outcome();
        o.scrollBefore = f.getScrollY(); o.pressX = p[0]; o.pressY = p[1];
        final long down = SystemClock.uptimeMillis();
        send(f, MotionEvent.ACTION_DOWN, down, p[0], p[1]);
        ShadowLooper.idleMainLooper(ViewConfiguration.getLongPressTimeout() + 100, TimeUnit.MILLISECONDS);
        o.afterPress = f.hasSelection() ? selected(f) : "";
        o.scrollAfterPress = f.getScrollY();
        if (f.getLayout() != null) {
            final int line = f.getLayout().getLineForOffset(at + word.length() / 2); // the pressed character's line (a long word may wrap)
            o.pressLineTop = f.getLayout().getLineTop(line) + f.getTotalPaddingTop() - f.getScrollY(); o.pressLineBottom = f.getLayout().getLineBottom(line) + f.getTotalPaddingTop() - f.getScrollY();
            o.wordLeft = f.getLayout().getPrimaryHorizontal(at) + f.getTotalPaddingLeft(); o.wordRight = f.getLayout().getPrimaryHorizontal(at + word.length()) + f.getTotalPaddingLeft();
        }
        o.shapeAfterPress = shape(f);
        final int slop = ViewConfiguration.get(f.getContext()).getScaledTouchSlop();
        send(f, MotionEvent.ACTION_MOVE, down, p[0] + slop / 4f, p[1] + 1);
        send(f, MotionEvent.ACTION_MOVE, down, p[0] - slop / 4f, p[1]);
        ShadowLooper.idleMainLooper();
        o.afterJitter = f.hasSelection() ? selected(f) : "";
        final float far = Math.min(f.getWidth() - 6f, p[0] + 90f);
        for (int step = 1; step <= 6; step++) { send(f, MotionEvent.ACTION_MOVE, down, p[0] + (far - p[0]) * step / 6f, p[1]); ShadowLooper.idleMainLooper(30, TimeUnit.MILLISECONDS); }
        o.afterMove = f.hasSelection() ? selected(f) : "";
        send(f, cancel ? MotionEvent.ACTION_CANCEL : MotionEvent.ACTION_UP, down, far, p[1]);
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS);
        o.afterUp = f.hasSelection() ? selected(f) : "";
        o.shapeAfterUp = shape(f);
        if (f instanceof ViewerUrlTextView v) o.selecting = v.selecting();
        return o;
    }

    @Test public void theHarnessGestureOnAnOrdinaryTextViewSelectsThenKeepsTheWord() {
        // NEGATIVE CONTROL for the oracle itself: an ordinary selectable TextView must select the pressed word and ignore the jitter. (Cycle 8, R9: this move does not show an
        // extension on the host; ViewerCycle8HostTest's controls do, with a target beyond the slop on the pressed line, an active drag and an action mode at UP.)
        final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
        try {
            final TextView f = attach(controller, new TextView(controller.get()), 150, LONG);
            final Outcome o = gesture(f, LONG, "session", false);
            System.out.println("GESTURE7 control press=\"" + o.afterPress + "\" jitter=\"" + o.afterJitter + "\" move=\"" + o.afterMove + "\" up=\"" + o.afterUp + "\"");
            assertEquals("session", o.afterPress);
            assertEquals("a jitter inside the touch slop leaves the word", "session", o.afterJitter);
            // (the framework did not extend under these synthetic MOVEs on the host even for an ordinary view, so extension itself is not asserted anywhere in this class)
            assertTrue("a deliberate move never drops the word: \"" + o.afterMove + "\"", o.afterMove.contains("session"));
            assertEquals(o.afterMove, o.afterUp);
        } finally { controller.pause().stop().destroy(); }
    }

    @Test public void aLongPressOnALowerDesignLineKeepsItsWordAnchoredThroughJitterDeliberateMoveAndUp() {
        for (boolean capped : new boolean[] {true, false}) for (boolean zorro : new boolean[] {false, true}) for (String word : new String[] {"session", "synthetic-medium", "resource-file-name"}) {
            final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
            try {
                final ViewerUrlTextView f = owner(13, zorro, ViewerUrlBreaks.Kind.URL, !capped);
                attach(controller, f, 150, LONG);
                assertTrue("the design layout carries units before the press", f.unitSpans() > 0);
                final Outcome o = gesture(f, LONG, word, false);
                final String where = (capped ? "capped " : "unbounded ") + (zorro ? "E " : "B ") + word;
                System.out.println("GESTURE7 " + where + " press=\"" + o.afterPress + "\" jitter=\"" + o.afterJitter + "\" move=\"" + o.afterMove + "\" up=\"" + o.afterUp + "\" pressY=" + o.pressY + " anchorLine=[" + o.pressLineTop + "," + o.pressLineBottom + "] pressX=" + o.pressX + " wordX=[" + o.wordLeft + "," + o.wordRight + "] scroll " + o.scrollBefore + "->" + o.scrollAfterPress);
                assertFalse(where + ": a word is selected by the long press", o.afterPress.isEmpty());
                final ActivityController<Activity> twin = Robolectric.buildActivity(Activity.class).setup();
                try {
                    final TextView control = attach(twin, new TextView(twin.get()), 150, LONG);
                    final Outcome c = gesture(control, LONG, word, false);
                    assertEquals(where + ": the selected word is the one an ordinary view selects at that character", c.afterPress, o.afterPress);
                } finally { twin.pause().stop().destroy(); }
                assertEquals(where + ": a jitter inside the touch slop changes nothing", o.afterPress, o.afterJitter);
                assertTrue(where + ": a deliberate move extends from the anchor word, it never drops it (" + o.afterMove + ")", o.afterMove.contains(o.afterPress));
                assertEquals(where + ": UP keeps the extension", o.afterMove, o.afterUp);
                if (capped && o.scrollAfterPress > 0 && o.scrollAfterPress < overflowOf(f)) assertTrue(where + ": the anchored word's line stays under the finger (finger y " + o.pressY + ", line " + o.pressLineTop + ".." + o.pressLineBottom + ")", o.pressY >= o.pressLineTop - 2 && o.pressY <= o.pressLineBottom + 2);
                assertEquals(where + ": canonical text", LONG, f.getText().toString());
                assertEquals(where + ": the layout does not reshape between press and UP", o.shapeAfterPress, o.shapeAfterUp);
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void theHarnessCancelOnAnOrdinaryTextViewForComparison() {
        final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
        try {
            final TextView f = attach(controller, new TextView(controller.get()), 150, LONG);
            final Outcome o = gesture(f, LONG, "session", true);
            System.out.println("GESTURE7 control-cancel press=\"" + o.afterPress + "\" up=\"" + o.afterUp + "\" pressed=" + f.isPressed());
        } finally { controller.pause().stop().destroy(); }
    }

    @Test public void aCancelledGestureAfterTheLongPressLeavesASelfConsistentState() {
        final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
        try {
            final ViewerUrlTextView f = owner(13, true, ViewerUrlBreaks.Kind.URL, false);
            attach(controller, f, 150, LONG);
            final Outcome o = gesture(f, LONG, "session", true);
            System.out.println("GESTURE7 cancel press=\"" + o.afterPress + "\" jitter=\"" + o.afterJitter + "\" up=\"" + o.afterUp + "\" selecting=" + o.selecting + " modes=" + f.actionModes());
            // (an ordinary selectable TextView is also still pressed after this CANCEL on the host: theHarnessCancelOnAnOrdinaryTextViewForComparison)
            assertEquals("the state follows the range: selecting exactly while a range or an action mode exists", f.hasSelection() || f.actionModes() > 0, f.selecting());
            assertEquals(LONG, f.getText().toString());
        } finally { controller.pause().stop().destroy(); }
    }

    // ---- F3: a capped address inside the scrolling Save sheet ---------------------------------------------------------------------------

    private static int top(View root, View view) { int y = 0; for (View v = view; v != root && v != null; v = (View) v.getParent()) y += v.getTop() - (v.getParent() instanceof View p ? p.getScrollY() : 0); return y; }

    @Test public void aTouchDragOnTheCappedSaveAddressScrollsTheAddressBeforeTheSheetAndHandsOverAtItsEnds() {
        final Application application = app();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        for (var skin : Appearance.Skin.values()) {
            final var selected = Appearance.defaults().select(skin).mode(Appearance.Mode.LIGHT);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
            final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class)).setup();
            try {
                final AppearanceActivity host = controller.get();
                final android.content.res.Configuration config = new android.content.res.Configuration(host.getResources().getConfiguration());
                config.fontScale = 2f;
                host.getResources().updateConfiguration(config, host.getResources().getDisplayMetrics());
                final float density = host.getResources().getDisplayMetrics().density;
                final FrameLayout frame = new FrameLayout(host);
                // (cycle 8: the sheet column pins Close below its scrolling body; the drag hand-over is to that body)
                final View sheetRoot = host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host, R.layout.webview_save_dialog), frame, false);
                frame.addView(sheetRoot, new FrameLayout.LayoutParams(Math.round(320 * density), Math.round(480 * density)));
                final ScrollView sheet = sheetRoot.findViewById(R.id.save_sheet_scroll);
                host.setContentView(frame, new FrameLayout.LayoutParams(Math.round(320 * density), Math.round(480 * density)));
                controller.visible();
                final ViewerUrlTextView url = sheet.findViewById(R.id.save_sheet_url);
                ViewerUrlBreaks.show(url, ActualViewerSceneHostTest.LONG_URL.repeat(3), ViewerUrlBreaks.Kind.URL, false);
                ShadowLooper.idleMainLooper();
                frame.measure(View.MeasureSpec.makeMeasureSpec(Math.round(320 * density), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(Math.round(480 * density), View.MeasureSpec.EXACTLY));
                frame.layout(0, 0, frame.getMeasuredWidth(), frame.getMeasuredHeight());
                final int fieldOverflow = url.getLayout().getHeight() + url.getTotalPaddingTop() + url.getTotalPaddingBottom() - url.getHeight();
                final View content = sheet.getChildAt(0);
                final int sheetOverflow = content.getHeight() - sheet.getHeight();
                assertTrue(skin + ": the real compact sheet scrolls (" + sheetOverflow + ")", sheetOverflow > 0);
                assertTrue(skin + ": the capped address overflows (" + fieldOverflow + ")", fieldOverflow > 0);
                final float x = url.getLeft() + 40f;
                final float y0 = top(sheet, url) + url.getHeight() * 0.8f;
                final long down = SystemClock.uptimeMillis();
                send(sheet, MotionEvent.ACTION_DOWN, down, x, y0);
                float y = y0;
                for (int i = 0; i < 6; i++) { y -= 14f; send(sheet, MotionEvent.ACTION_MOVE, down, x, y); }
                final int fieldAfterFirst = url.getScrollY(), sheetAfterFirst = sheet.getScrollY();
                System.out.println("SAVESHEET7 " + skin + " fieldOverflow=" + fieldOverflow + " sheetOverflow=" + sheetOverflow + " after84px field=" + fieldAfterFirst + " sheet=" + sheetAfterFirst);
                assertTrue(skin + ": the drag scrolled the address (field " + fieldAfterFirst + ", sheet " + sheetAfterFirst + ")", fieldAfterFirst > 0);
                assertEquals(skin + ": the sheet did not take the drag while the address still has lines below", 0, sheetAfterFirst);
                send(sheet, MotionEvent.ACTION_UP, down, x, y);
                ShadowLooper.idleMainLooper();
                for (int stroke = 0; stroke < 60 && url.getScrollY() < fieldOverflow; stroke++) {
                    final long d = SystemClock.uptimeMillis();
                    float yy = top(sheet, url) + url.getHeight() * 0.9f - sheet.getScrollY();
                    send(sheet, MotionEvent.ACTION_DOWN, d, x, yy);
                    for (int i = 0; i < 12; i++) { yy -= 14f; send(sheet, MotionEvent.ACTION_MOVE, d, x, yy); }
                    send(sheet, MotionEvent.ACTION_UP, d, x, yy);
                    ShadowLooper.idleMainLooper();
                    if (url.getScrollY() < fieldOverflow) assertEquals(skin + ": the sheet stays put while the address still scrolls (stroke " + stroke + ")", 0, sheet.getScrollY());
                }
                assertEquals(skin + ": every line of the address is reachable by touch", fieldOverflow, url.getScrollY());
                // a second drag from the same place, at the end, now moves the sheet (hand-over); the actions below become reachable
                final long down2 = SystemClock.uptimeMillis();
                float y2 = top(sheet, url) + url.getHeight() * 0.8f - sheet.getScrollY();
                send(sheet, MotionEvent.ACTION_DOWN, down2, x, y2);
                for (int i = 0; i < 10; i++) { y2 -= 14f; send(sheet, MotionEvent.ACTION_MOVE, down2, x, Math.max(2f, y2)); }
                send(sheet, MotionEvent.ACTION_UP, down2, x, Math.max(2f, y2));
                ShadowLooper.idleMainLooper();
                System.out.println("SAVESHEET7 " + skin + " after end drag: field=" + url.getScrollY() + " sheet=" + sheet.getScrollY());
                assertTrue(skin + ": at the end of the address the same drag hands over to the sheet", sheet.getScrollY() > 0);
            } finally { controller.pause().stop().destroy(); }
        }
    }

    // ---- F8: Shift+arrow in a read-only field: superseded in cycle 8 (R9) by ViewerCycle8HostTest.movementKeysThatExtendSwitchOnceAndKeysThatOnlyMoveTheCaretCostNothingWithAFrameBetweenKeys,
    // whose ordinary control shows the extension first, keeps a frame between keys and compares non-empty selections (this class's version compared "" with "").

    // ---- F4: Zorro's archiving progress ---------------------------------------------------------------------------------------------------

    @Test public void zorroArchivingProgressKeepsTheSensitiveClauseInEveryLocaleAndShowsTheFileNameAsPlainMonospace() {
        final Application application = app();
        final String[][] clause = {{"en", "sensitive information"}, {"cs", "citlivé informace"}, {"es", "información sensible"}, {"ru", "конфиденциальные сведения"}};
        for (String[] locale : clause) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale[0]));
            for (var skin : Appearance.Skin.values()) {
                final var selected = Appearance.defaults().select(skin).mode(Appearance.Mode.LIGHT);
                assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
                final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class)).setup();
                try {
                    final AppearanceActivity host = controller.get();
                    final FrameLayout frame = new FrameLayout(host);
                    final View root = host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host, R.layout.webview_info_dialog), frame, false);
                    frame.addView(root);
                    ViewerPresentation.showArchiveProgress(root, true, "website-www.theguardian.com-v_19-10-2026_14-02-11.mht");
                    final TextView note = root.findViewById(R.id.info_note), body = root.findViewById(R.id.info_label), path = root.findViewById(R.id.info_path);
                    final String where = locale[0] + " " + skin;
                    if (skin == Appearance.Skin.ZORRO) {
                        assertEquals(where + ": E's note is the complete note", host.getString(R.string.archive_progress_note), note.getText().toString());
                        assertTrue(where + ": the note says archives may hold sensitive information (" + note.getText() + ")", note.getText().toString().contains(locale[1]));
                        assertTrue(where + ": the note starts with the capture explanation", note.getText().toString().startsWith(host.getString(R.string.archive_progress_explain)));
                        assertNull(where + ": the file name is plain monospace, not in a well", path.getBackground());
                        assertEquals(where + ": and carries no padding of the well", 0, path.getPaddingLeft());
                        assertEquals(where + ": the file name is shown whole", "website-www.theguardian.com-v_19-10-2026_14-02-11.mht", path.getText().toString());
                    } else {
                        assertEquals(where + ": B keeps its body text", host.getString(R.string.archive_progress_explain), body.getText().toString());
                    }
                } finally { controller.pause().stop().destroy(); }
            }
        }
    }
}
