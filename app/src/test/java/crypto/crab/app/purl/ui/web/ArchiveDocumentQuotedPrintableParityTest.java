package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.Test;

/** Acceptance parity only: the unchanged strict ordinary MIME path is the oracle. */
public class ArchiveDocumentQuotedPrintableParityTest {
    private static final String MIME_PREFIX = "MIME-Version: 1.0\r\n"
            + "Content-Type: multipart/related; boundary=qp-parity; type=\"text/html\"\r\n\r\n"
            + "--qp-parity\r\nContent-Type: text/html; charset=utf-8\r\n"
            + "Content-Location: https://saved.invalid/parity\r\n"
            + "Content-Transfer-Encoding: quoted-printable\r\n\r\n";
    private static final String HTML_PREFIX = "<html><body>";
    private static final String HTML_SUFFIX = "</body></html>";

    @Test public void hexAndRepeatedEqualsMatchStrictOrdinaryDecode() {
        // Assert an accepted anchor so two always-refusing paths cannot pass this suite.
        assertEquals(ArchiveDocument.Format.MHT,
                parity("valid hex anchor", inside("=3D=41=4a=4A")).format);
        String[] fragments = {"=00", "=09=20", "=C3=A9", "=GG", "=0g", "=g0",
                "==", "===", "==41", "=3D=GG"};
        int accepted = 0;
        for (int i = 0; i < fragments.length; i++) {
            if (parity("hex/equals case " + i, inside(fragments[i])).format != null) accepted++;
        }
        // Actual configured decoder tolerates these warnings; pin observed behavior without dropping parity.
        assertEquals("Pinned tolerated malformed hex/equals fixtures",fragments.length,accepted);
        assertTrue("Configured strict decoder refuses bare LF",
                parity("strict bare-LF refusal anchor",inside("a\nb")).format==null);
    }

    @Test public void softBreaksAndBareLineEndingsMatchStrictOrdinaryDecode() {
        String[] fragments = {"a=\r\nb", "a=\nb", "a=\rb", "a\r\nb", "a\nb", "a\rb",
                "a= \r\nb", "a=\t\r\nb", "a=\r\n=\r\nb", "a\r\r\nb"};
        for (int i = 0; i < fragments.length; i++)
            parity("line ending case " + i, inside(fragments[i]));
    }

    @Test public void incompleteEscapesAndBlanksAtPartEofMatchStrictOrdinaryDecode() {
        String[] endings = {"=", "=4", "=G", "==", "=\r", "=\n", "=\r\n",
                " ", "\t", " \t ", "= ", "=\t", "\r", "\n"};
        for (int i = 0; i < endings.length; i++) {
            // The delimiter's leading CRLF is MIME framing, not a completion of this escape.
            parity("part EOF case " + i, HTML_PREFIX + HTML_SUFFIX + endings[i]);
        }
    }

    @Test public void interiorAndTrailingWhitespaceMatchStrictOrdinaryDecode() {
        String[] fragments = {"a b", "a\tb", "a \t b", "a \r\nb", "a\t\r\nb",
                "a \t \r\nb", "a \nb", "a\t\rb", "a =\r\nb", "a\t=\r\nb",
                "a=\r\n b", "a=\r\n\tb"};
        for (int i = 0; i < fragments.length; i++)
            parity("whitespace case " + i, inside(fragments[i]));
    }

    @Test public void rawControlsAndHighBytesMatchStrictOrdinaryDecode() {
        // ISO-8859-1 below preserves these exact octets; this does not test HTML text indexing.
        int[] octets = {0, 1, 8, 11, 12, 31, 127, 128, 255};
        for (int octet : octets) {
            parity("raw octet " + octet, inside("a" + (char) octet + "b"));
            parity("escape then raw octet " + octet, inside("a=" + (char) octet + "b"));
        }
    }

    @Test public void tokenSequencesAcrossSourceAndBodyBufferEdgesMatchStrictOrdinaryDecode() {
        String[] sequences = {"=3D", "=\r\n", "=G0", "==41", " \t\r\n"};
        int[] edges = {4094, 4095, 4096, 8191};
        for (boolean sourceOffset : new boolean[]{false, true}) {
            for (int offset : edges) {
                int bodyOffset = offset - (sourceOffset ? MIME_PREFIX.length() : 0);
                String prefix = HTML_PREFIX + padding(bodyOffset - HTML_PREFIX.length());
                for (int i = 0; i < sequences.length; i++) {
                    String label = (sourceOffset ? "source" : "body") + " offset " + offset + " sequence " + i;
                    parity(label, prefix + sequences[i] + "x" + HTML_SUFFIX);
                }
                parity((sourceOffset ? "source" : "body") + " offset " + offset + " truncated hex EOF",
                        prefix + "=4");
            }
        }
    }

    private static String inside(String fragment) { return HTML_PREFIX + fragment + HTML_SUFFIX; }

    private static String padding(int count) {
        assertTrue(count >= 0);
        // Avoid accidentally testing MIME's physical-line ceiling instead of decoder boundaries.
        return ("x".repeat(62) + "\r\n").repeat(count / 64) + "x".repeat(count % 64);
    }

    private static Outcome parity(String label, String body) {
        byte[] bytes = (MIME_PREFIX + body + "\r\n--qp-parity--\r\n")
                .getBytes(StandardCharsets.ISO_8859_1);
        assertTrue("Fixtures must remain small: " + label, bytes.length < 12 * 1024);
        Outcome ordinary = ordinary(bytes);
        Outcome validation = validation(bytes);
        assertEquals(label + ": ordinary=" + ordinary + ", validation=" + validation,
                ordinary.format, validation.format);
        if (ordinary.format != null) assertEquals(label, ArchiveDocument.Format.MHT, ordinary.format);
        return ordinary;
    }

    private static Outcome ordinary(byte[] bytes) {
        try {
            return new Outcome(ArchiveDocument.read(new ByteArrayInputStream(bytes), () -> false).format, null);
        } catch (IOException refusal) {
            return new Outcome(null, refusal);
        }
    }

    private static Outcome validation(byte[] bytes) {
        try {
            return new Outcome(ArchiveDocument.validateOwnedSnapshot(bytes, () -> false), null);
        } catch (IOException refusal) {
            return new Outcome(null, refusal);
        }
    }

    private static final class Outcome {
        final ArchiveDocument.Format format;
        final IOException refusal;
        Outcome(ArchiveDocument.Format format, IOException refusal) {
            this.format = format;
            this.refusal = refusal;
        }
        @Override public String toString() {
            return format != null ? format.toString() : refusal.getClass().getSimpleName() + ": " + refusal.getMessage();
        }
    }
}
