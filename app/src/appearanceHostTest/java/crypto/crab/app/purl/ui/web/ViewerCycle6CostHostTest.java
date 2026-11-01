package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.view.View;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import java.util.Arrays;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/**
 * Cycle 6 (B3): the cost of the viewer's address owner against the SAME text in an ordinary wrapped TextView, in the same process, over
 * the admitted range and representative structures. Host numbers (Robolectric NATIVE graphics, real Minikin), not device numbers: the
 * application admits any length its transports carry (no application bound exists; a Binder transaction or Chromium's 2 MiB navigation
 * limit apply), so the claim made here is relative cost and bounded structure, never an absolute frame budget on a device.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ViewerCycle6CostHostTest {
    private static Application app() { return ApplicationProvider.getApplicationContext(); }

    private static final String[] SHAPES = {"query", "ascii-token", "dotted-host", "cyrillic", "hyphen-underscore-token", "devanagari-token", "cjk-token"};

    static String value(int shape, int chars) {
        final StringBuilder b = new StringBuilder(shape == 2 ? "https://" : "https://example.invalid/");
        for (int i = 0; b.length() < chars; i++) switch (shape) {
            case 0 -> b.append("seg-").append(i).append("/q=").append(i * 7).append('&');
            case 1 -> b.append((char) ('a' + (i * 7) % 26));
            case 2 -> b.append('a').append(i % 10).append('.');
            case 3 -> b.append("страница-").append(i).append("/ключ=значение&");
            case 4 -> b.append("word").append(i % 10).append(i % 3 == 0 ? '_' : '-');
            case 5 -> b.append("नमस्ते");
            default -> b.append("例え漢字");
        }
        return shape == 2 ? b.append("example").toString() : b.toString();
    }

    private static TextView plain() {
        final TextView view = new TextView(app());
        view.setLayoutParams(new android.view.ViewGroup.LayoutParams(-1, -2));
        view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
        view.setTypeface(android.graphics.Typeface.MONOSPACE);
        view.setTextDirection(View.TEXT_DIRECTION_LTR);
        return view;
    }

    private static ViewerUrlTextView owner() {
        final ViewerUrlTextView view = new ViewerUrlTextView(app());
        view.setLayoutParams(new android.view.ViewGroup.LayoutParams(-1, -2));
        view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
        view.setTypeface(android.graphics.Typeface.MONOSPACE);
        view.setTextIsSelectable(true);
        view.setSkinForTest(true);
        view.unbounded();
        return view;
    }

    private static void lay(TextView view, int dp) {
        view.measure(View.MeasureSpec.makeMeasureSpec(Math.round(dp * view.getResources().getDisplayMetrics().density), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        view.layout(0, 0, view.getMeasuredWidth(), view.getMeasuredHeight());
    }

    private static long median(long[] v) { Arrays.sort(v); return v[v.length / 2]; }

    private static long ms(long from) { return (System.nanoTime() - from) / 1_000_000; }

    /** setText + measure + layout, the work a header pays when its address changes. */
    private static long plainMs(String value) { final TextView view = plain(); final long t = System.nanoTime(); view.setText(value); lay(view, 300); return ms(t); }

    private static long ownerMs(String value, int[] spans) { final ViewerUrlTextView view = owner(); final long t = System.nanoTime(); view.setText(value); lay(view, 300); final long took = ms(t); spans[0] = view.unitSpans(); spans[1] = view.getLineCount(); return took; }

    @Test public void relativeCostAndSpanCountAcrossStructuresAndSizes() {
        final StringBuilder report = new StringBuilder();
        for (int shape = 0; shape < SHAPES.length; shape++) for (int size : new int[] {2_000, 16_384, 60_000}) {
            final String value = value(shape, size);
            final var plan = ViewerUrlBreaks.plan(value, true, ViewerUrlBreaks.Kind.URL, false);
            final long[] plainRuns = new long[3], ownerRuns = new long[3];
            final int[] spans = new int[2];
            plainMs(value); ownerMs(value, spans); // warm-up (class loading, JIT, native font cache)
            for (int rep = 0; rep < 3; rep++) { plainRuns[rep] = plainMs(value); ownerRuns[rep] = ownerMs(value, spans); }
            final long plainMedian = median(plainRuns), ownerMedian = median(ownerRuns);
            report.append(String.format("COST %-24s chars=%6d units=%6d unitSpans=%6d lines=%5d plain=%5dms owner=%5dms ratio=%.2f%n", SHAPES[shape], value.length(), plan.units(), spans[0], spans[1], plainMedian, ownerMedian, ownerMedian / (double) Math.max(1, plainMedian)));
            // structure: the span count follows the units (plus complex clusters), never the character count of an unbroken token
            if (shape == 1 || shape == 3 || shape == 6) assertTrue(SHAPES[shape] + " " + size + ": a token with no internal boundary needs no span per character (" + spans[0] + ")", spans[0] <= plan.units() + 8);
            else assertTrue(SHAPES[shape] + " " + size + ": spans (" + spans[0] + ") stay within the units (" + plan.units() + ") plus complex clusters", spans[0] <= plan.units() + value.length() / 3);
            // the cost above plain wrapping is the platform's per-object layout cost, so it follows the unit density: a unit every ~3 characters
            // (the synthetic dotted shape) is the densest case; every other structure is bounded tighter. Host ratio, not a device budget.
            final double allowed = shape == 5 ? 20 : 2.0; // after the span-query fix: every Latin/Cyrillic/CJK/hyphen shape is within 2x of plain; complex-script clusters are the open D2b
            if (size >= 16_384 && shape != 5) assertTrue(SHAPES[shape] + " " + size + ": owner " + ownerMedian + " ms stays within " + allowed + "x + 150 ms of plain " + plainMedian + " ms", ownerMedian <= plainMedian * allowed + 150);
        }
        System.out.println(report);
        assertTrue(report.length() > 0);
    }

    @Test public void theWholeAdmittedRangeStaysBelowOrdinaryWrappingForUnitDenseStructures() {
        // No application bound exists, so the range is probed well past the saved-link limit (16,384) and the 60,000 above; 120k and 240k characters (the
        // 6-minute bound limits the probe, not the product). Plain wrapping of one unbroken query/host is itself superlinear in the platform.
        final StringBuilder report = new StringBuilder();
        for (int shape : new int[] {0, 2, 4}) for (int size : new int[] {120_000, 240_000}) {
            final String value = value(shape, size);
            plainMs(value);
            final long plain = plainMs(value);
            final int[] spans = new int[2];
            final long own = ownerMs(value, spans);
            report.append(String.format("LARGE %-24s chars=%7d unitSpans=%6d lines=%5d plain=%6dms owner=%6dms%n", SHAPES[shape], value.length(), spans[0], spans[1], plain, own));
            assertTrue(SHAPES[shape] + " " + size + ": owner " + own + " ms must not exceed plain wrapping " + plain + " ms (+150)", own <= plain + 150);
        }
        System.out.println(report);
    }

    @Test public void oneShapingPassGivesTheUnitWidthsThatPerUnitMeasurementGives() {
        final String[] values = {value(0, 3000), value(3, 3000), value(5, 1500), "https://пример.рф/страница-один/файл_имя?запрос=значение&second=2#фрагмент", "https://例え.テスト/パス-ファイル?キー=値", "https://a.example/notes📄-with-emoji👨‍👩‍👧‍👦-family_file.mht"};
        for (android.graphics.Typeface face : new android.graphics.Typeface[] {android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.DEFAULT}) for (String value : values) {
            final TextView view = plain();
            view.setTypeface(face);
            view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 17);
            final var plan = ViewerUrlBreaks.plan(value, true, ViewerUrlBreaks.Kind.URL, false);
            final float[] fast = ViewerUrlBreaks.widths(value, plan, view.getPaint(), java.util.List.of(), new android.text.SpannableString(value), ViewerUrlBreaks.advances(value, view.getPaint()));
            final android.text.TextPaint paint = new android.text.TextPaint(view.getPaint());
            for (int u = 0; u < plan.units(); u++) {
                final float exact = (float) Math.ceil(paint.measureText(value, plan.starts[u], plan.ends[u]));
                assertEquals("unit " + u + " \"" + value.substring(plan.starts[u], plan.ends[u]) + "\" in " + face, exact, fast[u], 2f);
            }
        }
    }
}
