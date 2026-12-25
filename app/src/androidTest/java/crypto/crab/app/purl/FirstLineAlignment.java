package crypto.crab.app.purl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Rect;
import android.util.Log;
import android.view.View;
import android.widget.TextView;

/** Measure the rendered cue and the first text baseline after layout on the UI thread. */
public final class FirstLineAlignment {
    private FirstLineAlignment() {}

    public static void assertAligned(View icon, TextView message) {
        assertTrue("Icon laid out", icon.isShown() && icon.isLaidOut()
                && icon.getWidth() > 0 && icon.getHeight() > 0);
        assertTrue("Message laid out", message.isShown() && message.isLaidOut()
                && message.getWidth() > 0 && message.getHeight() > 0);
        assertNotNull(message.getLayout());
        assertTrue("Nonempty first line", message.getLineCount() > 0
                && message.getLayout().getLineWidth(0) > 0 && message.getBaseline() >= 0);

        int[] cue = new int[2];
        int[] text = new int[2];
        icon.getLocationOnScreen(cue);
        message.getLocationOnScreen(text);
        Rect visible = new Rect();
        boolean shown = icon.getGlobalVisibleRect(visible);
        float iconCenter = cue[1] + icon.getHeight() / 2f;
        int baseline = text[1] + message.getBaseline() - message.getScrollY();
        var metrics = message.getPaint().getFontMetrics();
        float lineCenter = baseline + (metrics.ascent + metrics.descent) / 2f;
        float density = message.getResources().getDisplayMetrics().density;
        String geometry = icon.getResources().getResourceEntryName(icon.getId())
                + " screen=(" + cue[0] + "," + cue[1] + ") " + icon.getWidth() + "x" + icon.getHeight()
                + " visibleInRoot=" + visible + " centerY=" + iconCenter
                + " textScreen=(" + text[0] + "," + text[1] + ") " + message.getWidth() + "x" + message.getHeight()
                + " lines=" + message.getLineCount() + " baselineY=" + baseline
                + " ascent=" + metrics.ascent + " descent=" + metrics.descent + " firstCenterY=" + lineCenter
                + " density=" + density + " deltaDp=" + (iconCenter - lineCenter) / density;
        Log.i("FirstLineAlignment", geometry);
        // The global rectangle rounds translated edges outward. A fractional
        // translation can add one pixel, but cannot shrink the visible span.
        int extraWidth = visible.width() - icon.getWidth();
        int extraHeight = visible.height() - icon.getHeight();
        assertTrue("Icon fully visible " + geometry, shown && extraWidth >= 0 && extraWidth <= 1
                && extraHeight >= 0 && extraHeight <= 1);
        assertEquals(geometry, lineCenter, iconCenter, 2f * density);
    }
}
