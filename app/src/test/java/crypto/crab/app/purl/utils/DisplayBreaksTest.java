package crypto.crab.app.purl.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The display-only break rule: where break opportunities exist, and that the canonical characters are never altered. */
public final class DisplayBreaksTest {
    private static final String Z = "​", N = " ", W = "⁠";

    private static String stripped(String display) { return display.replace(Z, "").replace(W, "").replace(N, " "); }

    @Test public void urlBreaksOnlyAfterTheAllowedDelimiters() {
        final String url = "wss://relay.magic-wormhole.io:4000/v1";
        assertEquals("wss://" + Z + "relay." + Z + "magic-" + Z + "wormhole." + Z + "io:4000/" + Z + "v1", DisplayBreaks.url(url));
        assertEquals(url, DisplayBreaks.url(url).replace(Z, ""));
    }

    @Test public void neverBreaksBeforeAHyphenInsideSchemeOrInsideARun() {
        final String shown = DisplayBreaks.url("https://a.b/x--y?q=1&r=2#f");
        assertFalse(shown.contains(Z + "-"));
        assertFalse(shown.contains("https" + Z));
        assertFalse(shown.contains("/" + Z + "/"));
        assertFalse(shown.matches(".*[A-Za-z0-9]" + Z + "[A-Za-z0-9].*"));
        assertTrue(shown.contains("?" + Z + "q=") || shown.contains("?q=" + Z));
        assertEquals("https://a.b/x--y?q=1&r=2#f", shown.replace(Z, ""));
    }

    @Test public void aNumberNeverSeparatesFromItsUnit() {
        assertEquals("Kept: 0" + N + "bytes of 256" + N + "MiB", DisplayBreaks.text("Kept: 0 bytes of 256 MiB"));
        assertEquals("Pending: 48" + N + "211" + N + "bytes / 64" + N + "MiB", DisplayBreaks.text("Pending: 48 211 bytes / 64 MiB"));
        assertEquals("0" + N + "байт из 256" + N + "МиБ", DisplayBreaks.text("0 байт из 256 МиБ"));
        assertEquals("Items: 2. Saved 3", DisplayBreaks.text("Items: 2. Saved 3").replace(N, " "));
    }

    @Test public void htmlMhtStaysWholeAndOnlyAcronymPairsAreJoined() {
        assertEquals("Import saved HTML/" + W + "MHT", DisplayBreaks.text("Import saved HTML/MHT"));
        assertEquals("and/or", DisplayBreaks.text("and/or"));
    }

    @Test public void textFindsSchemeUrlsHostsAndFileNames() {
        final String message = "Mailbox: wss://relay.magic-wormhole.io:4000/v1\nFile relay: transit.magic-wormhole.io:4001\nsynthetic.bin";
        final String shown = DisplayBreaks.text(message);
        assertTrue(shown.contains("transit." + Z + "magic-" + Z + "wormhole." + Z + "io:4001"));
        assertTrue(shown.contains("synthetic." + Z + "bin"));
        assertEquals(message, stripped(shown));
    }

    @Test public void compoundWordsMayBreakOnlyAfterTheirHyphen() {
        assertEquals("Офлайн-" + Z + "снимок", DisplayBreaks.text("Офлайн-снимок"));
        assertEquals("Re-" + Z + "edit", DisplayBreaks.text("Re-edit"));
        assertEquals("a - b", DisplayBreaks.text("a - b"));
        assertEquals("2026-10-18", DisplayBreaks.text("2026-10-18"));
    }

    @Test public void ordinaryProseIsUntouched() {
        assertEquals("e.g. a sentence. Another one.", DisplayBreaks.text("e.g. a sentence. Another one."));
        assertEquals("", DisplayBreaks.text(null));
    }
}
