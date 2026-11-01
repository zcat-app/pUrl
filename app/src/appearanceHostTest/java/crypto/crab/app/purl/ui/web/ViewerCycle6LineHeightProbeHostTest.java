package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.SpannedString;
import android.view.View;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/** Cycle 6 continuation PROBE: why do line tops differ by 2px between the stock-container build and the SpanBuffer build of the same units? */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ViewerCycle6LineHeightProbeHostTest {
    private static String tops(TextView v) { final StringBuilder b = new StringBuilder(); for (int i = 0; i < Math.min(5, v.getLineCount()); i++) b.append(v.getLayout().getLineTop(i)).append(i < 4 ? "," : ""); return b + " h=" + v.getHeight(); }

    @Test public void sameTextInFourContainersAtThePixelSizesTheConsentUses() {
        final Application app = ApplicationProvider.getApplicationContext();
        final String text = "This request has been paused for over a minute:\nGET " + ActualViewerSceneHostTest.LONG_URL + "\nIt is not sent until you decide.";
        final var plan = ViewerUrlBreaks.plan(text, false, ViewerUrlBreaks.Kind.URL, true);
        final StringBuilder out = new StringBuilder();
        for (float px : new float[] {16f, 32f, 56f}) for (int w : new int[] {630, 1608}) {
            final StringBuilder row = new StringBuilder("LINEH px=" + px + " w=" + w);
            String stockSpannable = null, spanBuffer = null;
            for (int variant = 0; variant < 5; variant++) {
                final TextView v = new TextView(app);
                v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px); v.setLineSpacing(0, 1.25f);
                final android.text.SpannableStringBuilder stock = new android.text.SpannableStringBuilder(text);
                final ViewerUrlBreaks.SpanBuffer buffer = new ViewerUrlBreaks.SpanBuffer(text);
                for (int u = 0; u < plan.units(); u++) { stock.setSpan(new ViewerUrlBreaks.Unit(), plan.starts[u], plan.ends[u], Spannable.SPAN_EXCLUSIVE_EXCLUSIVE); buffer.setSpan(new ViewerUrlBreaks.Unit(), plan.starts[u], plan.ends[u], Spannable.SPAN_EXCLUSIVE_EXCLUSIVE); }
                switch (variant) {
                    case 0 -> v.setText(new SpannedString(stock));
                    case 1 -> v.setText(stock, TextView.BufferType.SPANNABLE);
                    case 2 -> { v.setSpannableFactory(new Spannable.Factory() { @Override public Spannable newSpannable(CharSequence t) { return t == buffer ? buffer : super.newSpannable(t); } }); v.setText(buffer, TextView.BufferType.SPANNABLE); }
                    case 3 -> v.setText(text);
                    default -> { v.setText(new SpannedString(stock), TextView.BufferType.SPANNABLE); }
                }
                v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)); v.layout(0, 0, w, v.getMeasuredHeight());
                if (variant == 1) stockSpannable = tops(v);
                if (variant == 2) spanBuffer = tops(v);
                row.append(" | ").append(new String[] {"SpannedString", "stock SSB SPANNABLE", "SpanBuffer SPANNABLE", "no units", "SpannedString->SPANNABLE copy"}[variant]).append(' ').append(tops(v));
            }
            out.append(row).append('\n');
            assertEquals("the unit buffer lays out exactly as the stock Spannable buffer does (px " + px + ", w " + w + ")", stockSpannable, spanBuffer);
        }
        System.out.println(out);
        assertTrue(out.length() > 0);
    }

    @Test public void realMessageAtManyWidthsSpannableBufferVersusSpannedString() {
        final Application app = ApplicationProvider.getApplicationContext();
        final String text = "This request has been paused for over a minute:\nGET " + ActualViewerSceneHostTest.LONG_URL + "\nIt is not sent until you decide.";
        final StringBuilder out = new StringBuilder();
        int differing = 0, cases = 0;
        for (int hyph : new int[] {android.text.Layout.HYPHENATION_FREQUENCY_NONE, android.text.Layout.HYPHENATION_FREQUENCY_NORMAL}) for (int strategy : new int[] {android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE, android.graphics.text.LineBreaker.BREAK_STRATEGY_HIGH_QUALITY}) for (int w = 220; w <= 700; w += 20) {
            final ViewerUrlTextView mine = new ViewerUrlTextView(app);
            mine.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16); mine.setLineSpacing(0, 1.3f); mine.setBreakStrategy(strategy); mine.setHyphenationFrequency(hyph);
            mine.setUrlsOnly(true); mine.setSkinForTest(false); mine.unbounded(); mine.setText(text);
            mine.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)); mine.layout(0, 0, w, mine.getMeasuredHeight());
            final TextView old = new TextView(app);
            old.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16); old.setLineSpacing(0, 1.3f); old.setBreakStrategy(strategy); old.setHyphenationFrequency(hyph);
            old.setText(new SpannedString(mine.getText()));
            old.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)); old.layout(0, 0, w, old.getMeasuredHeight());
            cases++;
            final StringBuilder a = new StringBuilder(), b = new StringBuilder();
            for (int l = 0; l < mine.getLineCount(); l++) a.append(mine.getLayout().getLineTop(l)).append(':').append(mine.getLayout().getLineEnd(l)).append(' ');
            for (int l = 0; l < old.getLineCount(); l++) b.append(old.getLayout().getLineTop(l)).append(':').append(old.getLayout().getLineEnd(l)).append(' ');
            if (!a.toString().equals(b.toString())) { differing++; if (differing <= 3) out.append("LINEH differs hyph=" + hyph + " strategy=" + strategy + " w=" + w + "\n  SPANNABLE+SpanBuffer: " + a + "\n  SpannedString copy : " + b + "\n"); }
        }
        out.append("LINEH cases " + cases + " differing " + differing + "\n");
        System.out.println(out);
        assertTrue(out.length() > 0);
    }

    @Test public void productionViewVersusItsOwnTextAsAnImmutableSpannedString() {
        final Application app = ApplicationProvider.getApplicationContext();
        final String text = "This request has been paused for over a minute:\nGET https://very-long-subdomain-name.example.invalid/some/path?utm_source=a&b=c\nIt is not sent.";
        final StringBuilder out = new StringBuilder();
        for (int strategy : new int[] {android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE, android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED, android.graphics.text.LineBreaker.BREAK_STRATEGY_HIGH_QUALITY}) for (boolean pad : new boolean[] {true, false}) {
            final ViewerUrlTextView mine = new ViewerUrlTextView(app);
            mine.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16); mine.setLineSpacing(0, 1.3f); mine.setBreakStrategy(strategy); mine.setIncludeFontPadding(pad);
            mine.setUrlsOnly(true); mine.setSkinForTest(false); mine.unbounded(); mine.setText(text);
            final int w = 380;
            mine.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)); mine.layout(0, 0, w, mine.getMeasuredHeight());
            final TextView old = new TextView(app);
            old.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16); old.setLineSpacing(0, 1.3f); old.setBreakStrategy(strategy); old.setIncludeFontPadding(pad);
            old.setText(new SpannedString(mine.getText()));
            old.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)); old.layout(0, 0, w, old.getMeasuredHeight());
            out.append("LINEH strategy ").append(strategy).append(" pad ").append(pad).append(" | production view ").append(tops(mine)).append(" | same text as stock SpannedString ").append(tops(old)).append('\n');
        }
        System.out.println(out);
        assertTrue(out.length() > 0);
    }

    @Test public void probe() {
        final Application app = ApplicationProvider.getApplicationContext();
        final String text = "This request has been paused for over a minute:\nGET https://very-long-subdomain-name.example.invalid/some/path?utm_source=a&b=c\nIt is not sent.";
        final var plan = ViewerUrlBreaks.plan(text, false, ViewerUrlBreaks.Kind.URL, true);
        final StringBuilder out = new StringBuilder();
        for (int variant = 0; variant < 4; variant++) {
            final TextView v = new TextView(app);
            v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16); v.setLineSpacing(0, 1.3f);
            final Spannable body;
            if (variant == 0) { body = new SpannableString(text); for (int u = 0; u < plan.units(); u++) body.setSpan(new ViewerUrlBreaks.Unit(), plan.starts[u], plan.ends[u], Spannable.SPAN_EXCLUSIVE_EXCLUSIVE); v.setText(new SpannedString(body)); }
            else { final ViewerUrlBreaks.SpanBuffer b = new ViewerUrlBreaks.SpanBuffer(text); for (int u = 0; u < plan.units(); u++) b.setSpan(variant == 2 ? new ViewerUrlBreaks.Unit(-1, 0, new ViewerUrlBreaks.Metrics()) : new ViewerUrlBreaks.Unit(), plan.starts[u], plan.ends[u], Spannable.SPAN_EXCLUSIVE_EXCLUSIVE); body = b;
                v.setSpannableFactory(new Spannable.Factory() { @Override public Spannable newSpannable(CharSequence t) { return t == b ? b : super.newSpannable(t); } }); v.setText(b, TextView.BufferType.SPANNABLE); }
            if (variant == 3) { /* ordinary text, no units: the reference */ v.setText(text); }
            v.measure(View.MeasureSpec.makeMeasureSpec(380, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            v.layout(0, 0, v.getMeasuredWidth(), v.getMeasuredHeight());
            out.append("LINEH variant ").append(variant).append(' ').append(new String[] {"stock SpannedString", "SpanBuffer", "SpanBuffer shared-metrics unit", "no units"}[variant]).append(": ").append(tops(v)).append('\n');
        }
        System.out.println(out);
        assertTrue(out.length() > 0);
    }
}
