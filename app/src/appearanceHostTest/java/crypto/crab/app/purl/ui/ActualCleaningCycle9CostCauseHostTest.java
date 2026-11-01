package crypto.crab.app.purl.ui;

import android.app.Application;
import android.graphics.Typeface;
import android.graphics.text.LineBreaker;
import android.text.DynamicLayout;
import android.text.Layout;
import android.text.NoCopySpan;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.style.MetricAffectingSpan;
import androidx.test.core.app.ApplicationProvider;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/**
 * Cycle 9, F1 cause isolation (diagnostic: prints CAUSE lines; asserts only that the variants that are meant to wrap identically do). Clear's field typography (monospace 17sp,
 * 1.3 spacing, simple breaks, no hyphenation) at the phone field width, laid out by the platform's own builders, with paired variants of the SAME dense link:
 * plain String (StaticLayout), Editable (DynamicLayout), Editable with no-op run cuts after delimiters, and a control with a space every 64 characters (different characters).
 * If the per-line cost grows with the total length for the first two and not for the others, the cost is the platform measuring each line in the context of the whole space-free run.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCleaningCycle9CostCauseHostTest {
    static final int WIDTH = 574;

    /** A metric-affecting span that changes nothing: only a style-run boundary for the platform's measurement. */
    static final class Cut extends MetricAffectingSpan implements NoCopySpan {
        @Override public void updateMeasureState(TextPaint paint) { }
        @Override public void updateDrawState(TextPaint paint) { }
    }

    static TextPaint paint() {
        final Application application = ApplicationProvider.getApplicationContext();
        final var paint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
        paint.density = application.getResources().getDisplayMetrics().density;
        paint.setTextSize(17 * application.getResources().getDisplayMetrics().scaledDensity);
        paint.setTypeface(Typeface.MONOSPACE);
        return paint;
    }

    static Layout staticLayout(CharSequence text, TextPaint paint) {
        return StaticLayout.Builder.obtain(text, 0, text.length(), paint, WIDTH).setBreakStrategy(LineBreaker.BREAK_STRATEGY_SIMPLE)
                .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE).setLineSpacing(0, 1.3f).setIncludePad(true).build();
    }
    static Layout dynamicLayout(CharSequence text, TextPaint paint) {
        return DynamicLayout.Builder.obtain(text, paint, WIDTH).setBreakStrategy(LineBreaker.BREAK_STRATEGY_SIMPLE)
                .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE).setLineSpacing(0, 1.3f).setIncludePad(true).build();
    }

    /** No-op cuts right after a delimiter, at most every {@code every} characters. */
    static SpannableStringBuilder cut(String text, int every) {
        final var b = new SpannableStringBuilder(text);
        int last = 0;
        for (int i = 1; i < text.length(); i++)
            if (i - last >= every && "/?&#=.-_:".indexOf(text.charAt(i - 1)) >= 0) { b.setSpan(new Cut(), last, i, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); last = i; }
        if (last < text.length()) b.setSpan(new Cut(), last, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return b;
    }

    static String spaced(String text) {
        final var b = new StringBuilder(text);
        for (int i = 64; i < b.length(); i += 64) b.setCharAt(i, ' ');
        return b.toString();
    }

    interface Build { Layout make(); }
    static long[] timed(Build build) {
        final long s = System.nanoTime();
        final Layout l = build.make();
        return new long[]{(System.nanoTime() - s) / 1_000_000, l.getLineCount()};
    }

    static void sameLines(String what, Layout expected, Layout actual) {
        assertEquals(what + ": line count", expected.getLineCount(), actual.getLineCount());
        for (int i = 0; i < expected.getLineCount(); i++) {
            assertEquals(what + ": end of line " + i, expected.getLineEnd(i), actual.getLineEnd(i));
            assertEquals(what + ": width of line " + i, expected.getLineWidth(i), actual.getLineWidth(i), 0f);
        }
    }

    @Test public void perLineCostVersusTotalLengthForEachVariant() {
        final var paint = paint();
        staticLayout(ActualCleaningCycle7HostTest.dense(4096), paint);     // warm-up
        for (final int n : new int[]{32768, 65536, 131072, 262144}) {
            final String text = "https://example.com/" + ActualCleaningCycle7HostTest.dense(n - 20);
            final long[] a = timed(() -> staticLayout(text, paint));
            final long[] b = timed(() -> dynamicLayout(new SpannableStringBuilder(text), paint));
            final long[] c = timed(() -> dynamicLayout(cut(text, 64), paint));
            final long[] d = timed(() -> staticLayout(spaced(text), paint));
            System.out.println("CAUSE n=" + n + " staticString ms=" + a[0] + " lines=" + a[1] + " msPerKiloLine=" + (1000 * a[0] / Math.max(1, a[1]))
                    + " | dynamicEditable ms=" + b[0] + " lines=" + b[1] + " msPerKiloLine=" + (1000 * b[0] / Math.max(1, b[1]))
                    + " | dynamicEditableCut64 ms=" + c[0] + " lines=" + c[1] + " msPerKiloLine=" + (1000 * c[0] / Math.max(1, c[1]))
                    + " | controlSpaceEvery64 ms=" + d[0] + " lines=" + d[1]);
        }
        final String text = "https://example.com/" + ActualCleaningCycle7HostTest.dense(32748);
        sameLines("cut64 vs plain", staticLayout(text, paint), dynamicLayout(cut(text, 64), paint));
    }

    /** Precomputed (background-capable) measurement: is the quadratic part in the measurement, which a worker could do, or in the line breaking, which a layout always does? */
    @Test public void precomputedMeasurementDoesNotRemoveTheLineBreakingCost() {
        final var paint = paint();
        for (final int n : new int[]{65536, 131072}) {
            final String text = "https://example.com/" + ActualCleaningCycle7HostTest.dense(n - 20);
            final var params = new android.text.PrecomputedText.Params.Builder(paint).setBreakStrategy(LineBreaker.BREAK_STRATEGY_SIMPLE)
                    .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE).build();
            final long s = System.nanoTime();
            final var precomputed = android.text.PrecomputedText.create(text, params);
            final long measured = System.nanoTime();
            final Layout l = staticLayout(precomputed, paint);
            final long laid = System.nanoTime();
            final long[] plain = timed(() -> staticLayout(text, paint));
            System.out.println("CAUSE-PRECOMPUTED n=" + n + " precomputeMs=" + (measured - s) / 1_000_000 + " layoutOfPrecomputedMs=" + (laid - measured) / 1_000_000 + " lines=" + l.getLineCount()
                    + " | plainLayoutMs=" + plain[0]);
        }
    }

    /** The Zorro field's cheap unfocused layout is its display units; once it is focused (ordinary wrapping, plain string) the platform charges the same quadratic cost. */
    @Test public void zorroFieldPaysTheOrdinaryCostWhenItIsFocused() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (final int n : new int[]{65536, 262144}) {
            final String text = "https://example.com/" + ActualCleaningCycle7HostTest.dense(n - 20);
            ActualCleaningHostTest.select(application, "en", 0, crypto.crab.app.purl.utils.Appearance.Skin.ZORRO, crypto.crab.app.purl.utils.Appearance.Mode.LIGHT);
            final long t0 = System.nanoTime();
            final var controller = ActualCleaningCycle5HostTest.launch(application, crypto.crab.app.purl.utils.ViewUtils.URL_TO_PROCESS, text);
            try {
                final PurlActivity activity = controller.get();
                ActualCleaningCycle5HostTest.layout(activity, 0, 3);
                final long launched = System.nanoTime();
                final var field = (UrlEditText) activity.findViewById(crypto.crab.app.purl.R.id.base_url);
                final int shapedLines = field.getLayout().getLineCount();
                assertTrue(UrlBreaks.isShaped(field.getText()));
                final long f0 = System.nanoTime();
                field.requestFocus();
                ActualCleaningCycle5HostTest.layout(activity, 0, 1);
                final long f1 = System.nanoTime();
                assertFalse("focused: the plain string", UrlBreaks.isShaped(field.getText()));
                final int plainLines = field.getLayout().getLineCount();
                System.out.println("CAUSE-ZORRO-FOCUS n=" + n + " unfocusedLaunchMs=" + (launched - t0) / 1_000_000 + " unitLines=" + shapedLines
                        + " | focusToOrdinaryMs=" + (f1 - f0) / 1_000_000 + " ordinaryLines=" + plainLines + " msPerKiloLine=" + (1000 * (f1 - f0) / 1_000_000 / Math.max(1, plainLines)));
            } finally { controller.pause().stop().destroy(); }
        }
    }

    /** Where the main thread is while the plain dense link is laid out: the top frames, sampled. */
    @Test public void sampledFramesOfThePlainDenseLayout() throws Exception {
        final var paint = paint();
        final String text = "https://example.com/" + ActualCleaningCycle7HostTest.dense(262124);
        final Thread main = Thread.currentThread();
        final Map<String, Integer> counts = new HashMap<>();
        final boolean[] stop = {false};
        final var sampler = new Thread(() -> {
            while (!stop[0]) {
                final var stack = main.getStackTrace();
                if (stack.length > 0) {
                    final var key = new StringBuilder();
                    for (int i = 0; i < Math.min(3, stack.length); i++) key.append(stack[i].getClassName().replaceAll(".*\\.", "")).append('.').append(stack[i].getMethodName()).append(" < ");
                    synchronized (counts) { counts.merge(key.toString(), 1, Integer::sum); }
                }
                try { Thread.sleep(2); } catch (InterruptedException e) { return; }
            }
        });
        sampler.start();
        final long[] t = timed(() -> dynamicLayout(new SpannableStringBuilder(text), paint));
        stop[0] = true;
        sampler.join();
        System.out.println("CAUSE-SAMPLE dynamicEditable n=262144 ms=" + t[0] + " lines=" + t[1]);
        counts.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(8).forEach(e -> System.out.println("CAUSE-SAMPLE " + e.getValue() + " " + e.getKey()));
    }
}
