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
 * Cycle 8 cost evidence for the Clear dense-link launch (NEW-3), in one process: the production Activity (launch phases timed, forced passes, layouts of Clear's field counted by the
 * field itself) next to the reconstructed ORIGINAL two-field screen of {@link ActualCleaningCycle7CostBaselineHostTest} for the same link. Numbers are printed (PAIRED lines); the
 * asserted structure is that a long link is laid out ONCE, at the field's real width, in the phone and in the wide pane. Host timing, one machine: not a device or ANR claim,
 * and the baseline omits the original Activity's own launch work.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCleaningCycle8CostCausalHostTest {
    private void run(Appearance.Skin skin, int profile, int length, boolean baseline) throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final String text = "https://example.com/" + ActualCleaningCycle7HostTest.dense(length - 20);
        long baselineMs = -1;
        int baselineLines = -1;
        // cycle 9: the baseline is built at the profile's own density (it was built at the host default density 1.0 before, half the phone's lines at the same pixel width)
        ActualCleaningHostTest.select(application, "en", profile, skin, Appearance.Mode.LIGHT);
        if (baseline) {
            final var ctx = new android.view.ContextThemeWrapper(application, androidx.appcompat.R.style.Theme_AppCompat_Light);
            final var fields = new ActualCleaningCycle7CostBaselineHostTest.CountingEdit[2];
            final var column = ActualCleaningCycle7CostBaselineHostTest.originalColumn(ctx, text, fields);
            final long start = System.nanoTime();
            ActualCleaningCycle7CostBaselineHostTest.forcePasses(column, 4);
            baselineMs = (System.nanoTime() - start) / 1_000_000;
            baselineLines = fields[0].getLayout().getLineCount();
        }
        ActualCleaningHostTest.select(application, "en", profile, skin, Appearance.Mode.LIGHT);
        final var intent = new Intent(application, PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS, text);
        final long t0 = System.nanoTime();
        final var controller = Robolectric.buildActivity(PurlActivity.class, intent);
        try {
            controller.create();
            final long create = System.nanoTime();
            controller.start().postCreate(null).resume().visible();
            final long visible = System.nanoTime();
            ActualCleaningCycle5HostTest.layout(controller.get(), profile, 3);
            final long end = System.nanoTime();
            final var base = (android.widget.EditText) controller.get().findViewById(R.id.base_url);
            assertEquals(length, base.length());
            final int lines = base.getLayout().getLineCount();
            final String builds = base instanceof PlainUrlEditText plain ? String.valueOf(plain.layoutBuilds()) : "n/a";
            System.out.println("PAIRED " + skin + " profile=" + profile + " n=" + length + " createMs=" + (create - t0) / 1_000_000 + " launchMs=" + (visible - t0) / 1_000_000 + " threeForcedPassesMs=" + (end - visible) / 1_000_000
                    + " wholeMs=" + (end - t0) / 1_000_000 + " fieldLayoutBuilds=" + builds + " fieldLines=" + lines + " fieldLayoutWidth=" + base.getLayout().getWidth()
                    + " | original-structure(4 passes, 2 fields) ms=" + baselineMs + " linesPerField=" + baselineLines);
            if (base instanceof PlainUrlEditText plain) {
                assertEquals("the long link is laid out once, at the field's real width", 1, plain.layoutBuilds());
                assertEquals(base.getWidth() - base.getCompoundPaddingLeft() - base.getCompoundPaddingRight(), base.getLayout().getWidth());
            }
        } finally { controller.pause().stop().destroy(); }
    }

    @Test public void clearPhone32768() throws Exception { run(Appearance.Skin.CLEAR, 0, 32768, true); }
    @Test public void clearWide32768() throws Exception { run(Appearance.Skin.CLEAR, 3, 32768, false); }
    @Test public void clearPhone262144() throws Exception { run(Appearance.Skin.CLEAR, 0, 262144, true); }
    @Test public void zorroPhone262144() throws Exception { run(Appearance.Skin.ZORRO, 0, 262144, false); }
}
