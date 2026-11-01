package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.Intent;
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
import static org.junit.Assert.*;

/**
 * Cycle 9, F1 (B dense cost), same process: the production Activity launched with the link and with a 64-character link (its fixed work), next to the original screen's two editable
 * fields built from the original attributes ({@link ActualCleaningCycle7CostBaselineHostTest}; a lower bound of the original Activity, which also inflates and binds the rest of its
 * screen), with the platform's coefficient per (line x link length) for each. COST lines are printed; the structure (one field layout at the real width) is asserted. Host timing only.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCleaningCycle9CostHostTest {
    private static long[] clear(Application application, int length) {
        final String text = "https://example.com/" + ActualCleaningCycle7HostTest.dense(length - 20);
        ActualCleaningHostTest.select(application, "en", 0, Appearance.Skin.CLEAR, Appearance.Mode.LIGHT);
        final long t0 = System.nanoTime();
        final var controller = Robolectric.buildActivity(PurlActivity.class, new Intent(application, PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS, text));
        try {
            controller.create().start().postCreate(null).resume().visible();
            ActualCleaningCycle5HostTest.layout(controller.get(), 0, 3);
            final long ms = (System.nanoTime() - t0) / 1_000_000;
            final var base = (PlainUrlEditText) controller.get().findViewById(R.id.base_url);
            assertEquals(length, base.length());
            assertEquals("the link is laid out once, at the field's real width", 1, base.layoutBuilds());
            return new long[]{ms, base.getLayout().getLineCount()};
        } finally { controller.pause().stop().destroy(); }
    }

    private static void pair(int n) {
        final Application application = ApplicationProvider.getApplicationContext();
        clear(application, 4096);      // warm-up of the inflation and the fonts
        final long[] fixed = clear(application, 64);
        final long[] c = clear(application, n);
        final String text = "https://example.com/" + ActualCleaningCycle7HostTest.dense(n - 20);
        final var ctx = new android.view.ContextThemeWrapper(application, androidx.appcompat.R.style.Theme_AppCompat_Light);
        final var fields = new ActualCleaningCycle7CostBaselineHostTest.CountingEdit[2];
        final var column = ActualCleaningCycle7CostBaselineHostTest.originalColumn(ctx, text, fields);
        final long s = System.nanoTime();
        ActualCleaningCycle7CostBaselineHostTest.forcePasses(column, 4);
        final long originalMs = (System.nanoTime() - s) / 1_000_000;
        final int originalLines = fields[0].getLayout().getLineCount();
        final double clearCoefficient = (c[0] - fixed[0]) * 1e6 / ((double) c[1] * n);
        final double originalCoefficient = originalMs * 1e6 / (2.0 * originalLines * n);
        System.out.println("COST n=" + n + " clearWholeMs=" + c[0] + " clearFixedMs(64 chars)=" + fixed[0] + " clearFieldLines=" + c[1] + " | originalTwoFieldsMs=" + originalMs + " originalLinesPerField=" + originalLines
                + String.format(" | ns per (line x char): clear=%.3f original=%.3f | line work ratio clear/original=%.2f", clearCoefficient, originalCoefficient, c[1] / (2.0 * originalLines)));
    }

    /**
     * Why cycle 8 compared against 5.85 s: its original-structure baseline was built before any device profile was selected, i.e. at the host's default density (1.0), while its
     * pixel width (822) is the phone profile's 411dp at density 2. The same reconstruction, same process, before and after selecting the phone profile.
     */
    @Test public void theOriginalBaselineDependsOnTheDensityItIsBuiltAt() {
        final Application application = ApplicationProvider.getApplicationContext();
        for (final int n : new int[]{65536, 262144}) {
            final String text = "https://example.com/" + ActualCleaningCycle7HostTest.dense(n - 20);
            for (final boolean phone : new boolean[]{false, true}) {
                if (phone) ActualCleaningHostTest.select(application, "en", 0, Appearance.Skin.CLEAR, Appearance.Mode.LIGHT);
                else org.robolectric.RuntimeEnvironment.setQualifiers("en-mdpi");
                final var ctx = new android.view.ContextThemeWrapper(application, androidx.appcompat.R.style.Theme_AppCompat_Light);
                final var fields = new ActualCleaningCycle7CostBaselineHostTest.CountingEdit[2];
                final var column = ActualCleaningCycle7CostBaselineHostTest.originalColumn(ctx, text, fields);
                final long s = System.nanoTime();
                ActualCleaningCycle7CostBaselineHostTest.forcePasses(column, 4);
                System.out.println("COST-DENSITY n=" + n + " profile=" + (phone ? "phone xhdpi (411dp)" : "host default") + " density=" + ctx.getResources().getDisplayMetrics().density
                        + " textPx=" + fields[0].getTextSize() + " fieldWidthPx=" + fields[0].getWidth() + " linesPerField=" + fields[0].getLayout().getLineCount() + " twoFieldsMs=" + (System.nanoTime() - s) / 1_000_000);
            }
        }
    }

    @Test public void clearAgainstTheOriginalStructure32768() { pair(32768); }
    @Test public void clearAgainstTheOriginalStructure65536() { pair(65536); }
    @Test public void clearAgainstTheOriginalStructure262144() { pair(262144); }

    /** The approved ordinary wrapping while selecting: what switching a maximal read-only link to it costs (the same platform line breaking as any ordinary field). */
    @Test public void switchingAMaximalReadOnlyLinkToOrdinaryWrapping() {
        for (final int n : new int[]{32768, 262144}) {
            final String text = "https://example.com/" + ActualCleaningCycle7HostTest.dense(n - 20);
            final var v = new UrlTextView(ActualCleaningCycle7HostTest.ctx());
            ActualCleaningCycle7HostTest.style(v, 574);
            v.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE);
            v.setTextIsSelectable(true);
            final long s = System.nanoTime();
            v.setText(text);
            ActualCleaningCycle7HostTest.measure(v, 574);
            final long design = (System.nanoTime() - s) / 1_000_000;
            final int designLines = v.getLayout().getLineCount();
            final long t = System.nanoTime();
            assertTrue(UrlBreaks.setPlainDisplay(v, true));
            final long ordinary = (System.nanoTime() - t) / 1_000_000;
            System.out.println("COST-SWITCH n=" + n + " designLayoutMs=" + design + " designLines=" + designLines + " | switchToOrdinaryMs=" + ordinary + " ordinaryLines=" + v.getLayout().getLineCount());
        }
    }
}
