package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.text.Selection;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.style.CharacterStyle;
import android.text.style.ForegroundColorSpan;
import android.text.style.MetricAffectingSpan;
import android.text.style.ParagraphStyle;
import android.text.style.ReplacementSpan;
import android.view.View;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import java.util.Random;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/**
 * Cycle 6 continuation: the unit-span buffer must answer the layout's span queries exactly as the stock buffer does (it exists only to remove an
 * O(N^2) scan), and the layout cost of the structures it serves must now grow with the input, not with its square.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ViewerCycle6SpanBufferHostTest {
    private static final Class<?>[] KINDS = {Object.class, CharacterStyle.class, MetricAffectingSpan.class, ReplacementSpan.class, ViewerUrlBreaks.Unit.class, ParagraphStyle.class,
            ForegroundColorSpan.class, android.text.NoCopySpan.class, android.text.SpanWatcher.class};

    private static void sameAnswers(String where, SpannableStringBuilder stock, SpannableStringBuilder fast, Random random) {
        final int length = stock.length();
        for (int q = 0; q < 4000; q++) {
            final int start = random.nextInt(length + 1), limit = start + random.nextInt(length - start + 1) + (random.nextInt(8) == 0 ? 5 : 0);
            for (Class<?> kind : KINDS) assertEquals(where + ": " + kind.getSimpleName() + " next transition after " + start + " before " + limit, stock.nextSpanTransition(start, limit, kind), fast.nextSpanTransition(start, limit, kind));
            assertEquals(where + ": null kind", stock.nextSpanTransition(start, limit, null), fast.nextSpanTransition(start, limit, null));
            assertEquals(where + ": getSpans is the stock answer", stock.getSpans(start, Math.min(length, limit), Object.class).length, fast.getSpans(start, Math.min(length, limit), Object.class).length);
        }
    }

    @Test public void theUnitBufferAnswersEverySpanTransitionQueryExactlyAsTheStockBufferDoes() {
        final Random random = new Random(20261026);
        for (int round = 0; round < 6; round++) {
            final StringBuilder b = new StringBuilder();
            while (b.length() < 600 + 400 * round) b.append("seg-").append(random.nextInt(99)).append(random.nextBoolean() ? "/q=" : "&").append(random.nextInt(9999));
            final String text = b.toString();
            final SpannableStringBuilder stock = new SpannableStringBuilder(text);
            final ViewerUrlBreaks.SpanBuffer fast = new ViewerUrlBreaks.SpanBuffer(text);
            // caller styles over parts, a zero-length span, a whole-text span, units in order, then selection spans like a selectable TextView's
            for (SpannableStringBuilder target : new SpannableStringBuilder[] {stock, fast}) {
                target.setSpan(new ForegroundColorSpan(1), 5, 40 + round, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                target.setSpan(new android.text.style.StyleSpan(1), 0, text.length(), Spannable.SPAN_INCLUSIVE_INCLUSIVE);
                target.setSpan(new android.text.style.RelativeSizeSpan(1f), 17, 17, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            final int[] cuts = new int[40 + 60 * round];
            for (int i = 0; i < cuts.length; i++) cuts[i] = (int) ((long) text.length() * i / cuts.length);
            for (int i = 0; i + 1 < cuts.length; i++) if (cuts[i + 1] > cuts[i]) {
                stock.setSpan(new ViewerUrlBreaks.Unit(), cuts[i], cuts[i + 1], Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                fast.setSpan(new ViewerUrlBreaks.Unit(), cuts[i], cuts[i + 1], Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            sameAnswers("round " + round + " after build", stock, fast, random);
            Selection.setSelection(stock, 3, 30); Selection.setSelection(fast, 3, 30);
            sameAnswers("round " + round + " with a selection", stock, fast, random);
            Selection.setSelection(stock, 100, 110); Selection.setSelection(fast, 100, 110);
            final Object oneStock = stock.getSpans(0, stock.length(), ViewerUrlBreaks.Unit.class)[2], oneFast = fast.getSpans(0, fast.length(), ViewerUrlBreaks.Unit.class)[2];
            stock.removeSpan(oneStock); fast.removeSpan(oneFast);
            sameAnswers("round " + round + " after removing a unit and moving the selection", stock, fast, random);
            stock.replace(10, 12, "XYZ"); fast.replace(10, 12, "XYZ");
            // an edit drops the display-only units (the owner never edits; it sets a new text), so the stock reference drops them too
            for (Object unit : stock.getSpans(0, stock.length(), ViewerUrlBreaks.Unit.class)) stock.removeSpan(unit);
            assertEquals("no unit survives an edit", 0, fast.getSpans(0, fast.length(), ViewerUrlBreaks.Unit.class).length);
            sameAnswers("round " + round + " after an edit", stock, fast, random);
            stock.clearSpans(); fast.clearSpans();
            sameAnswers("round " + round + " after clearSpans", stock, fast, random);
        }
    }

    private static long layoutMs(ViewerUrlTextView view, String value) {
        view.setText(value);
        final long t = System.nanoTime();
        view.measure(View.MeasureSpec.makeMeasureSpec(Math.round(300 * view.getResources().getDisplayMetrics().density), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        view.layout(0, 0, view.getMeasuredWidth(), view.getMeasuredHeight());
        return (System.nanoTime() - t) / 1_000_000;
    }

    private static ViewerUrlTextView owner(Application app) {
        final ViewerUrlTextView view = new ViewerUrlTextView(app);
        view.setLayoutParams(new android.view.ViewGroup.LayoutParams(-1, -2));
        view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
        view.setTypeface(android.graphics.Typeface.MONOSPACE);
        view.setSkinForTest(true);
        view.unbounded();
        return view;
    }

    @Test public void layoutOfDenseUnitStructuresGrowsWithTheInputNotItsSquare() {
        final Application app = ApplicationProvider.getApplicationContext();
        final StringBuilder report = new StringBuilder();
        for (int shape : new int[] {0, 2, 3}) {
            layoutMs(owner(app), ViewerCycle6CostHostTest.value(shape, 4_000));
            final long small = median(app, ViewerCycle6CostHostTest.value(shape, 16_384)), large = median(app, ViewerCycle6CostHostTest.value(shape, 49_152));
            report.append(String.format("GROWTH shape %d: 16,384 chars %d ms, 49,152 chars %d ms (3x input -> %.1fx time)%n", shape, small, large, large / (double) Math.max(1, small)));
            // linear growth is 3x; the quadratic scan this replaces gave 6-9x (measured: p03/q01). A generous bound that still separates them.
            assertTrue("shape " + shape + " must not grow quadratically: " + small + " -> " + large + " ms", large <= 4.5 * Math.max(small, 20) + 40);
        }
        System.out.println(report);
    }

    private static long median(Application app, String value) {
        final long[] runs = new long[3];
        for (int i = 0; i < 3; i++) runs[i] = layoutMs(owner(app), value);
        java.util.Arrays.sort(runs);
        return runs[1];
    }
}
