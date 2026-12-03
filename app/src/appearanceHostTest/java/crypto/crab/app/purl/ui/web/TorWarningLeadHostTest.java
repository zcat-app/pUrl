package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import android.app.Application;
import android.icu.text.BreakIterator;
import android.view.View;

import androidx.test.core.app.ApplicationProvider;

import crypto.crab.app.purl.R;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class, qualifiers = "en-w320dp-h640dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class TorWarningLeadHostTest {
    @Test public void tightLoadedStageUsesWholeWordsAtTwoLinesAndRestoresOriginalLead() {
        RuntimeEnvironment.setFontScale(2f);
        final var context = ApplicationProvider.<Application>getApplicationContext();
        final var warning = new TorWarningLead(context, null);
        warning.setTextSize(13);
        final String original = context.getString(R.string.tor_network_privacy_lead);
        warning.setLead(original);
        warning.setLoadedStageHeight(220);
        measure(warning, 155);

        assertTrue(warning.isCompact());
        assertEquals(2, warning.getLineCount());
        final String preview = warning.getText().toString();
        assertTrue(preview, preview.startsWith("DNS can leave Tor"));
        assertTrue(preview, preview.endsWith("…"));
        final String prefix = preview.substring(0, preview.length() - 1);
        final String compactLead = context.getString(R.string.tor_network_privacy_compact);
        assertTrue(compactLead.startsWith(prefix));
        final var breaks = BreakIterator.getWordInstance(warning.getTextLocale());
        breaks.setText(compactLead);
        assertTrue(preview, breaks.isBoundary(prefix.length()));

        warning.setLoadedStageHeight(0);
        measure(warning, 155);
        assertFalse(warning.isCompact());
        assertEquals(original, warning.getText().toString());
    }

    @Test public void normalLeadRemainsCompleteWhenThereIsRoom() {
        RuntimeEnvironment.setFontScale(1f);
        final var context = ApplicationProvider.<Application>getApplicationContext();
        final var warning = new TorWarningLead(context, null);
        warning.setTextSize(13);
        final String original = context.getString(R.string.tor_network_privacy_lead);
        warning.setLead(original);
        warning.setLoadedStageHeight(400);
        measure(warning, 155);

        assertFalse(warning.isCompact());
        assertEquals(original, warning.getText().toString());
    }

    private static void measure(View warning, int width) {
        warning.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        warning.layout(0, 0, warning.getMeasuredWidth(), warning.getMeasuredHeight());
    }
}
