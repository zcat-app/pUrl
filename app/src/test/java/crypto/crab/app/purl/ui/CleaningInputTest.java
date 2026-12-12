package crypto.crab.app.purl.ui;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CleaningInputTest {
    @Test public void onlyWhollyBlankInputIsRejected() {
        assertTrue(CleaningInput.blank(null));
        assertTrue(CleaningInput.blank(""));
        assertTrue(CleaningInput.blank(" \t\r\n\u00a0\u0085\u2007\u202f\u3000"));
        assertFalse(CleaningInput.blank("\u00a0https://example.org/%20 \t"));
        assertFalse(CleaningInput.blank("  é  "));
    }
}
