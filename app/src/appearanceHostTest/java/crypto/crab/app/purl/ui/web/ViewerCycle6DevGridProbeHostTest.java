package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.text.Spannable;
import android.view.View;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/** Cycle 6 continuation PROBE: complex-script layout time over text length N and span density D (host). Discriminates per-run x text-length cost from per-run constants. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ViewerCycle6DevGridProbeHostTest {
    private static long layout(Application app, String value, int everyWords, boolean latin) { return layout(app, value, everyWords, latin, 0); }

    /** spanKind 0 = Unit (replacement), 1 = foreground colour span (no replacement run). */
    private static long layout(Application app, String value, int everyWords, boolean latin, int spanKind) {
        final TextView view = new TextView(app);
        view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13); view.setTypeface(android.graphics.Typeface.MONOSPACE);
        view.setTextDirection(View.TEXT_DIRECTION_LTR);
        final ViewerUrlBreaks.SpanBuffer buffer = new ViewerUrlBreaks.SpanBuffer(value);
        final int word = latin ? 6 : 6;
        for (int w = 0, at = 0; at + word <= value.length(); w++, at += word) if (everyWords > 0 && w % everyWords == 0) buffer.setSpan(spanKind == 0 ? new ViewerUrlBreaks.Unit() : new android.text.style.ForegroundColorSpan(0xff102030), at + (latin ? 0 : 2), at + word, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        view.setSpannableFactory(new Spannable.Factory() { @Override public Spannable newSpannable(CharSequence t) { return t == buffer ? buffer : super.newSpannable(t); } });
        view.setText(buffer, TextView.BufferType.SPANNABLE);
        final long t = System.nanoTime();
        view.measure(View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        view.layout(0, 0, view.getMeasuredWidth(), view.getMeasuredHeight());
        return (System.nanoTime() - t) / 1_000_000;
    }

    @Test public void mechanism() {
        final Application app = ApplicationProvider.getApplicationContext();
        final StringBuilder out = new StringBuilder();
        for (int n : new int[] {16_368, 32_736, 65_472}) {
            final String value = ViewerCycle6CostHostTest.value(5, n).substring("https://example.invalid/".length());
            final StringBuilder paragraphs = new StringBuilder();
            for (int i = 0; i < value.length(); i += 600) paragraphs.append(value, i, Math.min(value.length(), i + 600)).append('\n');
            layout(app, value, 0, false);
            out.append(String.format("MECH chars=%6d | Unit every word: one paragraph %5dms | same text cut into 600-char paragraphs (probe only) %5dms | colour span every word (no replacement run) %5dms | plain %5dms%n",
                    value.length(), layout(app, value, 1, false), layout(app, paragraphs.toString(), 1, false), layout(app, value, 1, false, 1), layout(app, value, 0, false)));
        }
        System.out.println(out);
        assertTrue(out.length() > 0);
    }

    @Test public void buildCost() {
        final StringBuilder out = new StringBuilder();
        for (int round = 0; round < 2; round++) for (int n : new int[] {4_000, 8_000, 16_000, 32_000, 64_000}) {
            final String text = "x".repeat(n * 4);
            long t = System.nanoTime();
            final android.text.SpannableStringBuilder stock = new android.text.SpannableStringBuilder(text);
            for (int i = 0; i < n; i++) stock.setSpan(new ViewerUrlBreaks.Unit(), i * 4, i * 4 + 4, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            final long stockMs = (System.nanoTime() - t) / 1_000_000;
            t = System.nanoTime();
            final ViewerUrlBreaks.SpanBuffer fast = new ViewerUrlBreaks.SpanBuffer(text);
            for (int i = 0; i < n; i++) fast.setSpan(new ViewerUrlBreaks.Unit(), i * 4, i * 4 + 4, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            final long fastMs = (System.nanoTime() - t) / 1_000_000;
            t = System.nanoTime();
            final android.text.SpannableString array = new android.text.SpannableString(text);
            for (int i = 0; i < n; i++) array.setSpan(new ViewerUrlBreaks.Unit(), i * 4, i * 4 + 4, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            final ViewerUrlBreaks.SpanBuffer bulk = new ViewerUrlBreaks.SpanBuffer(array);
            final long bulkMs = (System.nanoTime() - t) / 1_000_000;
            t = System.nanoTime();
            final android.text.SpannableString only = new android.text.SpannableString(text);
            for (int i = 0; i < n; i++) only.setSpan(new ViewerUrlBreaks.Unit(), i * 4, i * 4 + 4, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            final long arrayOnlyMs = (System.nanoTime() - t) / 1_000_000;
            if (round == 1) out.append(String.format("BUILD spans=%6d: stock SSB.setSpan x N %5dms | SpannableString.setSpan x N alone %5dms | then SpanBuffer copy-ctor %5dms (total %5dms)%n", n, stockMs, arrayOnlyMs, bulkMs - arrayOnlyMs, bulkMs));
            if (round == 1) out.append(String.format("BUILD spans=%6d: SpanBuffer.setSpan x N (units outside the stock tree) %5dms%n", n, fastMs));
        }
        System.out.println(out);
        assertTrue(out.length() > 0);
    }

    @Test public void grid() {
        final Application app = ApplicationProvider.getApplicationContext();
        final StringBuilder out = new StringBuilder();
        for (String script : new String[] {"devanagari", "latin"}) for (int n : new int[] {8_184, 16_368, 32_736, 65_472}) {
            final String value = ViewerCycle6CostHostTest.value(script.equals("latin") ? 1 : 5, n).substring("https://example.invalid/".length());
            layout(app, value, 0, script.equals("latin"));
            out.append(String.format("GRID %-10s chars=%6d", script, value.length()));
            for (int every : new int[] {0, 64, 16, 4, 1}) out.append(String.format(" | span every %2d words (%5d spans): %5dms", every, every == 0 ? 0 : value.length() / 6 / every + 1, layout(app, value, every, script.equals("latin"))));
            out.append('\n');
        }
        System.out.println(out);
        assertTrue(out.length() > 0);
    }
}
