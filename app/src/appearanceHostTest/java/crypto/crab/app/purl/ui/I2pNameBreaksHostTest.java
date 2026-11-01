package crypto.crab.app.purl.ui;

import android.app.Application;
import android.graphics.Typeface;
import android.text.Spanned;
import android.text.style.ReplacementSpan;
import android.view.View;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/** Host checks of the name/b32 break opportunities: they add spans over existing characters and never a character. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class I2pNameBreaksHostTest {
    private static final String B32 = "mfrggzdfmztwq2lknnwg23tpobyxe43uovwgy3bamjrwk4tdnfzx.b32.i2p";

    private static String covered(Spanned text) {
        final var out = new StringBuilder();
        for (var span : text.getSpans(0, text.length(), ReplacementSpan.class)) {
            assertEquals("a break glyph covers exactly one character", text.getSpanStart(span) + 1, text.getSpanEnd(span));
            out.append(text.getSpanStart(span)).append(text.charAt(text.getSpanStart(span))).append(' ');
        }
        return out.toString();
    }

    @Test public void breakOpportunitiesAreSpansOverExistingCharactersAndAddNoCharacter() {
        for (String canonical : new String[] {"alpha.i2p", "charlie-synthetic-example-with-a-long-name.i2p", "a--b.c-.i2p", "-x.i2p", B32, "real\u200Bmarker-😀x.i2p", ""}) {
            final var text = I2pNameBreaks.text(canonical);
            assertEquals("the characters are exactly the canonical value", canonical, text.toString());
            assertEquals(canonical.length(), text.length());
            for (var span : text.getSpans(0, text.length(), ReplacementSpan.class)) {
                final char c = canonical.charAt(text.getSpanStart(span));
                assertTrue("only a hyphen, a dot or the last hash character before .b32.i2p carries a break opportunity: " + canonical,
                        c == '-' || c == '.' || canonical.endsWith(".b32.i2p") && text.getSpanStart(span) + 1 == canonical.length() - 8);
                assertEquals(text.getSpanStart(span) + 1, text.getSpanEnd(span));
            }
        }
        assertEquals("a hyphen before a letter, never the trailing one; the dot of the final .i2p stays with its label", "7- 17- 25- 30- 32- 37- ", covered(I2pNameBreaks.text("charlie-synthetic-example-with-a-long-name.i2p")));
        assertEquals("inside .b32.i2p nothing is a break point; the hash's last character lets the whole suffix move", "51x ", covered(I2pNameBreaks.text(B32)));
        assertEquals("a name's final .i2p is never preceded by a break point", "", covered(I2pNameBreaks.text("alpha.i2p")));
        assertEquals("a hyphen not followed by a letter or digit is not a break point", "", covered(I2pNameBreaks.text("a-.i2p")));
    }

    @Test public void formatKeepsTheFormattedStringExactAndSurvivesAMarkerInOtherArguments() {
        final Application application = ApplicationProvider.getApplicationContext();
        final String name = "charlie-synthetic-example-with-a-long-name.i2p", prov = "abc\u200Bd";
        final String expected = application.getString(R.string.i2p_names_identity, name, "DEST", B32, prov);
        final var formatted = I2pNameBreaks.format(application, R.string.i2p_names_identity, I2pNameBreaks.value(name), "DEST", I2pNameBreaks.value(B32), prov);
        assertEquals("the characters are exactly the formatted resource, including private-use and U+200B data", expected, formatted.toString());
        final int nameAt = expected.indexOf(name), b32At = expected.indexOf(B32);
        for (var span : formatted.getSpans(0, formatted.length(), ReplacementSpan.class)) {
            final int at = formatted.getSpanStart(span);
            assertTrue("break glyphs lie only inside the name and the b32", at >= nameAt && at < nameAt + name.length() || at >= b32At && at < b32At + B32.length());
        }
        assertFalse("something carries a break opportunity", covered(formatted).isEmpty());
    }

    @Test public void canonicalNamesWrapOnlyAtBreakPointsWhenASegmentFitsTheLine() {
        final Application application = ApplicationProvider.getApplicationContext();
        final String name = "charlie-synthetic-example-with-a-long-name.i2p";
        int frames = 0;
        for (int chars = 12; chars <= 44; chars++) {
            final var text = new TextView(application); text.setTextSize(16); text.setTypeface(Typeface.MONOSPACE);
            text.setText(I2pNameBreaks.text(name), TextView.BufferType.SPANNABLE);
            text.measure(View.MeasureSpec.makeMeasureSpec(Math.round(text.getPaint().measureText("m") * chars + 1), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            text.layout(0, 0, text.getMeasuredWidth(), text.getMeasuredHeight());
            final var layout = text.getLayout(); frames++;
            for (int i = 0; i < layout.getLineCount() - 1; i++) {
                final int end = layout.getLineEnd(i);
                if (Character.isLetterOrDigit(name.charAt(end - 1)) && Character.isLetterOrDigit(name.charAt(end))) {
                    int a = end, b = end; while (a > 0 && Character.isLetterOrDigit(name.charAt(a - 1))) a--; while (b < name.length() && Character.isLetterOrDigit(name.charAt(b))) b++;
                    assertFalse("at " + chars + " characters a line splits inside '" + name.substring(a, b) + "' although it fits a line", b - a <= chars && !name.substring(a, b).equals("i2p"));
                }
            }
        }
        assertEquals(33, frames);
    }
}
