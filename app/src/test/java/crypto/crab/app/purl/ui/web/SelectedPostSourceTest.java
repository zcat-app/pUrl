package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.model.ArchiveTestLimits;
import crypto.crab.app.purl.model.OwnedLibraryTest;
import crypto.crab.app.purl.model.SelectedPostCodec;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;

import static org.junit.Assert.*;

public class SelectedPostSourceTest {
    private static final String ORIGIN = "https://saved.invalid/folder/page";
    // Deliberately not valid PNG/JPEG pixels: identity extraction must never decode or assert validity.
    private static final byte[] IMAGE = {1, 2, 3, 4};

    private static SelectedPostSource.Quarantine read(byte[] bytes) throws IOException {
        return SelectedPostSource.read(bytes, () -> false);
    }
    private static SelectedPostSource.Quarantine html(String body) throws IOException {
        return read(("<!doctype html><html><body>" + body + "</body></html>").getBytes(StandardCharsets.UTF_8));
    }
    private static byte[] mime(String... parts) {
        StringBuilder wire = new StringBuilder("MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=BOUND\r\n\r\n");
        for (String part : parts) wire.append("--BOUND\r\n").append(part).append("\r\n");
        return wire.append("--BOUND--\r\n").toString().getBytes(StandardCharsets.US_ASCII);
    }
    private static String root(String body) {
        return part("text/html; charset=UTF-8", "<root>", ORIGIN, body.getBytes(StandardCharsets.UTF_8));
    }
    private static String part(String type, String id, String location, byte[] bytes) {
        return "Content-Type: " + type + "\r\n" + (id == null ? "" : "Content-ID: " + id + "\r\n")
                + (location == null ? "" : "Content-Location: " + location + "\r\n")
                + "Content-Transfer-Encoding: base64\r\n\r\n" + Base64.getEncoder().encodeToString(bytes);
    }
    private static String text(SelectedPostSource.Quarantine source) {
        StringBuilder result = new StringBuilder();
        for (SelectedPostSource.Entry entry : source.entries()) if (entry.text() != null) result.append(entry.text());
        return result.toString();
    }

    @Test public void textExcludesInertAndForeignTreesButPreservesCssHiddenTextAndOrder() throws Exception {
        var source = html("<div hidden style='display:none'>Hidden &amp; saved</div><script>evil()</script>"
                + "<style>secret</style><template>template</template>"
                + "<svg><foreignObject><p>foreign integration</p></foreignObject></svg>"
                + "<math><mtext>foreign text</mtext></math><p>Second</p>");
        assertEquals("Hidden & savedSecond", text(source));
        assertEquals(2, source.entries().size());
        assertEquals(ArchiveDocument.Format.HTML, source.format());
    }

    @Test public void headMetadataDoesNotBecomeTextOrAutomaticAttribution() throws Exception {
        var source = read("<!doctype html><html><head><title>Title</title><meta name=author content=Someone>"
                .concat("</head><body><p>Actual</p></body></html>").getBytes(StandardCharsets.UTF_8));
        assertEquals("Actual", text(source));
        assertEquals(1, source.entries().size());
    }

    @Test public void senderNormalizationIsExplicitAndMatchesAcceptedCodec() throws Exception {
        var source = html("<pre>A\r\nB\rC\u202eD\u2067E</pre>");
        assertEquals("A\nB\nC\\u202eD\\u2067E", text(source));
        // jsoup may normalize CR before the sender helper; changed here records the bidi transformation.
        assertTrue(source.entries().get(0).normalized());
        assertEquals(SelectedPostCodec.normalizeSenderText("A\nB\nC\u202eD\u2067E").getText(), text(source));
    }

    @Test public void malformedTextAndCharsetAreRefusalNotEmptyContent() {
        assertThrows(IOException.class, () -> html("<p>A\u0001B</p>"));
        byte[] malformed = "<!doctype html><html><body>x".getBytes(StandardCharsets.UTF_8);
        malformed[malformed.length - 1] = (byte) 0xff;
        assertThrows(IOException.class, () -> read(malformed));
        assertThrows(IOException.class, () -> read(mime(root("<meta charset='windows-1252'><p>conflict</p>"))));
    }

    @Test public void emptyContentIsDistinctFromNoscriptAmbiguity() throws Exception {
        assertTrue(html("<script>ignored</script><template>ignored</template>").entries().isEmpty());
        assertThrows(IOException.class, () -> html("<noscript>ignored</noscript><p>actual</p>"));
    }

    @Test public void exactCidAndSavedHttpLocationResolveWithoutRasterValidation() throws Exception {
        var source = read(mime(root("<p>Before</p><img src='cid:pic'><img src='https://saved.invalid/image'><p>After</p>"),
                part("image/png", "<pic>", "https://saved.invalid/image", IMAGE)));
        assertEquals("BeforeAfter", text(source));
        assertEquals(4, source.entries().size());
        assertSame(source.entries().get(1).part(), source.entries().get(2).part());
        assertEquals(1, source.entries().get(1).part().ordinal());
        assertEquals("image/png", source.entries().get(1).part().mimeType());
        assertArrayEquals(IMAGE, source.entries().get(1).part().bytes());
        assertNull(source.entries().get(1).omission());
    }

    @Test public void relativeMimeLocationUsesSavedRootAndSrcUsesSavedActiveBase() throws Exception {
        var source = read(mime(root("<base href='../other/'><img src='image'><img src='../folder/image'>"),
                part("image/jpeg", "<pic>", "image", IMAGE)));
        assertNull(source.entries().get(0).part());
        assertEquals(SelectedPostSource.Omission.MISSING, source.entries().get(0).omission());
        assertArrayEquals(IMAGE, source.entries().get(1).part().bytes());
    }

    @Test public void standaloneRelativeImageHasNoInventedOrigin() throws Exception {
        var source = html("<img src='relative'><img src='https://missing.invalid/x'><img srcset='data:image/png;base64,AQIDBA== 2x'>");
        assertEquals(3, source.entries().size());
        assertNull(source.entries().get(0).part());
        assertNull(source.entries().get(1).part());
        assertNull(source.entries().get(2).part());
    }

    @Test public void unsupportedBaseCannotFallBackToRootOrNeighbor() throws Exception {
        var source = read(mime(root("<base href='file:///private/'><img src='image'>"),
                part("image/png", "<pic>", "image", IMAGE)));
        assertNull(source.entries().get(0).part());
        assertEquals(SelectedPostSource.Omission.UNSUPPORTED, source.entries().get(0).omission());
    }

    @Test public void multipleActiveBasesRefuseSelectionButB4StillUsesFirst() throws Exception {
        byte[] bytes = mime(root("<base href='https://one.invalid/'><base href='https://two.invalid/'><a href=x>X</a>"));
        assertThrows(IOException.class, () -> read(bytes));
        var ordinary = ArchiveDocument.read(new java.io.ByteArrayInputStream(bytes), () -> false);
        assertEquals("https://one.invalid/x", ordinary.index.links.get(0).url);
    }

    @Test public void inertOrForeignBasesCannotSupplyMappingAuthority() throws Exception {
        var source = read(mime(root("<template><base href='https://evil.invalid/'></template>"
                + "<svg><foreignObject><base href='https://foreign.invalid/'></foreignObject></svg><img src='image'>"),
                part("image/png", "<pic>", "image", IMAGE)));
        assertArrayEquals(IMAGE, source.entries().get(0).part().bytes());
    }

    @Test public void canonicalSavedLocationAliasesRefuseRatherThanChooseAPart() {
        assertThrows(IOException.class, () -> read(mime(root("<img src='https://saved.invalid/pic'>"),
                part("image/png", "<one>", "https://saved.invalid:443/pic", IMAGE),
                part("image/jpeg", "<two>", "https://SAVED.invalid/pic", IMAGE))));
    }

    @Test public void duplicateAndMalformedIdsAndRootAreRefused() {
        assertThrows(IOException.class, () -> read(mime(root("x"), part("image/png", "<root>", null, IMAGE))));
        assertThrows(IOException.class, () -> read(mime(root("x"), part("image/png", "no-brackets", null, IMAGE))));
        assertThrows(IOException.class, () -> read(mime(part("image/png", "<pic>", null, IMAGE), root("x"))));
        assertThrows(IOException.class, () -> read(mime("Content-Type: multipart/related; boundary=INNER\r\n\r\n--INNER--")));
    }

    @Test public void unsupportedMediaIsOmittedWithoutTextOrSrcsetSubstitution() throws Exception {
        var source = read(mime(root("<img src='cid:gif' srcset='data:image/png;base64,AQIDBA== 2x'>"
                + "<video src='https://missing.invalid/video'>Fallback secrets</video>"
                + "<img src='file:///neighbor.png'><img src='content://neighbor'>"),
                part("image/gif", "<gif>", null, IMAGE)));
        assertEquals(4, source.entries().size());
        assertEquals("", text(source));
        for (var entry : source.entries()) {
            assertNull(entry.part()); assertEquals(SelectedPostSource.Omission.UNSUPPORTED, entry.omission());
        }
    }

    @Test public void inlinePartsRetainExactBytesWithStableDistinctIdentity() throws Exception {
        var source = html("<img src='data:image/png;base64,AQIDBA=='><img src='data:image/jpeg;base64,AQIDBA=='>");
        assertEquals(3, source.parts().size());
        assertEquals(1, source.entries().get(0).part().ordinal());
        assertEquals(2, source.entries().get(1).part().ordinal());
        assertArrayEquals(IMAGE, source.entries().get(0).part().bytes());
        assertNotSame(source.entries().get(0).part(), source.entries().get(1).part());
        assertEquals("image/jpeg", source.entries().get(1).part().mimeType());
    }

    @Test public void unsupportedInlineFormatsAreVisibleOmissionsAndMalformedDeclaredDataRefuses() throws Exception {
        var source = html("<img src='data:image/svg+xml,evil'><img src='data:image/png;charset=x;base64,AQIDBA=='>");
        for (var entry : source.entries()) assertEquals(SelectedPostSource.Omission.UNSUPPORTED, entry.omission());
        assertThrows(IOException.class, () -> html("<img src='data:image/png;base64,AQIDBA'>"));
        assertThrows(IOException.class, () -> html("<img src='data:image/png;base64,###'>"));
        assertThrows(IOException.class, () -> html("<img src='data:image/png;base64,'>"));
    }

    @Test public void immutableOriginalDecodedPartsAndListsDoNotExposeMutableInputs() throws Exception {
        byte[] input = mime(root("<p>Text</p><img src='cid:pic'>"), part("image/png", "<pic>", null, IMAGE));
        byte[] expected = input.clone();
        var source = read(input);
        input[0] ^= 1;
        source.original()[0] ^= 1;
        source.parts().get(1).bytes()[0] ^= 1;
        assertArrayEquals(expected, source.original());
        assertArrayEquals(IMAGE, source.entries().get(1).part().bytes());
        assertThrows(UnsupportedOperationException.class, () -> source.entries().clear());
        assertThrows(UnsupportedOperationException.class, () -> source.parts().clear());
    }

    @Test public void utf8TextBudgetAndEntryBudgetAcceptExactBoundaryThenRefuse() throws Exception {
        assertEquals(SelectedPostSource.TEXT_LIMIT, text(html("<pre>" + "x".repeat(SelectedPostSource.TEXT_LIMIT) + "</pre>")).length());
        assertThrows(IOException.class, () -> html("<pre>" + "x".repeat(SelectedPostSource.TEXT_LIMIT + 1) + "</pre>"));
        assertThrows(IOException.class, () -> html("<pre>" + "é".repeat(SelectedPostSource.TEXT_LIMIT / 2 + 1) + "</pre>"));
        assertEquals(512, html("<p>x</p>".repeat(512)).entries().size());
        assertThrows(IOException.class, () -> html("<p>x</p>".repeat(513)));
        assertThrows(IOException.class, () -> html("<img src='https://missing.invalid/x'>".repeat(513)));
    }

    @Test public void normalizedBidiExpansionCountsTowardUtf8TextBudget() {
        assertThrows(IOException.class, () -> html("<pre>" + "\u202e".repeat(SelectedPostSource.TEXT_LIMIT / 6 + 1) + "</pre>"));
    }

    @Test public void treeAndDepthBudgetsRefuseWholeSelectionRatherThanTruncate() {
        assertThrows(IOException.class, () -> html("<div>".repeat(128) + "x" + "</div>".repeat(128)));
        assertThrows(IOException.class, () -> html("<span></span>".repeat(32768)));
    }

    @Test public void archiveRootMimePartAndRasterByteCapsRefuseWithoutDecoderCalls() {
        assertThrows(IOException.class, () -> read(new byte[ArchiveDocument.INPUT_LIMIT + 1]));
        assertThrows(IOException.class, () -> html("x".repeat(ArchiveDocument.HTML_LIMIT)));
        String[] many = new String[257]; many[0] = root("x");
        for (int i = 1; i < many.length; i++) many[i] = part("text/plain", "<p" + i + ">", null, new byte[0]);
        assertThrows(IOException.class, () -> read(mime(many)));
        assertThrows(IOException.class, () -> read(mime(root("<img src='cid:pic'>"),
                part("image/png", "<pic>", null, new byte[SelectedPostSource.RASTER_BYTE_LIMIT + 1]))));
    }

    @Test public void relativeSavedPartWithoutLegacyBaseResolvesNormally() throws Exception {
        var source = read(mime(root("<img src='https://saved.invalid/folder/pic'>"),
                part("image/png", "<pic>", "pic", IMAGE)));
        assertEquals(1, source.entries().size());
        assertEquals(1, source.entries().get(0).part().ordinal());
        assertArrayEquals(IMAGE, source.entries().get(0).part().bytes());
    }

    @Test public void legacyBaseOnRootOrOuterRefusesSelectedSource() {
        String base = "Content-Base: https://different.invalid/elsewhere/\r\n";
        assertThrows(IOException.class, () -> read(mime(base + root("<p>Text</p>"))));
        byte[] wire = mime(root("<p>Text</p>"));
        assertThrows(IOException.class, () -> read((base + new String(wire, StandardCharsets.US_ASCII))
                .getBytes(StandardCharsets.US_ASCII)));
    }

    @Test public void legacyBaseOnNonRootRefusesRelativeCidAndAbsoluteIdentity() throws Exception {
        String[] references = {"https://saved.invalid/folder/pic", "cid:pic", "https://different.invalid/pic"};
        String[] locations = {"pic", null, "https://different.invalid/pic"};
        for (int i = 0; i < references.length; i++) {
            String rootPart = root("<img src='" + references[i] + "'>");
            String imagePart = part("image/png", "<pic>", locations[i], IMAGE);
            assertArrayEquals(IMAGE, read(mime(rootPart, imagePart)).entries().get(0).part().bytes());
            for (String value : new String[]{"https://different.invalid/elsewhere/", ""}) {
                String withBase = "Content-Base: " + value + "\r\n" + imagePart;
                assertThrows(IOException.class, () -> read(mime(rootPart, withBase)));
            }
        }
        // Whole-source refusal also applies when the base-bearing part is not referenced.
        assertThrows(IOException.class, () -> read(mime(root("<p>Text</p>"),
                "Content-Base: https://different.invalid/\r\n" + part("text/plain", "<unused>", null, IMAGE))));
    }

    @Test public void ordinaryB4IgnoresNonRootLegacyBaseButKeepsLinksIndex() throws Exception {
        String rootPart = root("<a href='next'>Next</a><img src='https://saved.invalid/folder/pic'>");
        String imagePart = part("image/png", "<pic>", "pic", IMAGE);
        byte[] baseline = mime(rootPart, imagePart);
        byte[] withBase = mime(rootPart, "Content-Base: https://different.invalid/elsewhere/\r\n" + imagePart);
        var control = ArchiveDocument.read(new java.io.ByteArrayInputStream(baseline), () -> false);
        var ordinary = ArchiveDocument.read(new java.io.ByteArrayInputStream(withBase), () -> false);
        assertEquals(ArchiveDocument.Format.MHT, ordinary.format);
        assertEquals(ArchiveDocument.IndexState.READY, ordinary.index.state);
        assertEquals(control.index.state, ordinary.index.state);
        assertEquals(2, ordinary.index.parts);
        assertEquals(1, ordinary.index.links.size());
        assertEquals(control.index.links.get(0).label, ordinary.index.links.get(0).label);
        assertEquals("Next", ordinary.index.links.get(0).label);
        assertEquals(control.index.links.get(0).url, ordinary.index.links.get(0).url);
        assertEquals("https://saved.invalid/folder/next", ordinary.index.links.get(0).url);
        assertThrows(IOException.class, () -> read(withBase));
    }

    @Test public void legacyCharsetSharesProvenDecoderAndRefusesAmbiguousRelativeQuery() throws Exception {
        var source = read(mime(part("text/html; charset=windows-1252", "<root>", ORIGIN,
                "<p>Café</p><img src='?q=café'>".getBytes(Charset.forName("windows-1252")))));
        assertEquals("Café", text(source));
        assertNull(source.entries().get(1).part());
        assertEquals(SelectedPostSource.Omission.UNSUPPORTED, source.entries().get(1).omission());
    }

    @Test public void cancellationDuringMimeTreeAndExtractionReturnsNoPartialResult() {
        byte[] input = mime(root("<p>x</p>".repeat(200)), part("image/png", "<pic>", null, IMAGE));
        assertThrows(InterruptedIOException.class, () -> SelectedPostSource.read(input, () -> true));
        var checks = new AtomicInteger();
        assertThrows(InterruptedIOException.class, () -> SelectedPostSource.read(input, () -> checks.incrementAndGet() > 100));
        assertTrue(checks.get() > 100);
    }

    private static byte[] exactPngBytes(int totalBytes, String tag) throws IOException {
        var idat = new ByteArrayOutputStream();
        try (var z = new DeflaterOutputStream(idat)) { z.write(new byte[]{0, (byte) 255, 0, 0, (byte) 255}); }
        byte[] idatBytes = idat.toByteArray();
        int baseLen = 8 + (12 + 13) + (12 + idatBytes.length) + 12;
        var out = new ByteArrayOutputStream(Math.max(baseLen, totalBytes));
        var d = new DataOutputStream(out);
        d.write(new byte[]{(byte) 137, 80, 78, 71, 13, 10, 26, 10});
        pngChunk(d, "IHDR", new byte[]{0, 0, 0, 1, 0, 0, 0, 1, 8, 6, 0, 0, 0});
        pngChunk(d, "IDAT", idatBytes);
        if (totalBytes > baseLen) {
            int dataLen = totalBytes - baseLen - 12;
            byte[] tagBytes = tag.getBytes(StandardCharsets.US_ASCII);
            assertTrue("PNG target too small for tEXt chunk", dataLen >= tagBytes.length + 1);
            byte[] text = new byte[dataLen];
            Arrays.fill(text, (byte) 'P');
            System.arraycopy(tagBytes, 0, text, 0, tagBytes.length);
            text[tagBytes.length] = 0;
            pngChunk(d, "tEXt", text);
        }
        pngChunk(d, "IEND", new byte[0]);
        byte[] result = out.toByteArray();
        if (totalBytes > baseLen) assertEquals(totalBytes, result.length);
        return result;
    }

    private static void pngChunk(DataOutputStream out, String name, byte[] data) throws IOException {
        byte[] type = name.getBytes(StandardCharsets.US_ASCII);
        out.writeInt(data.length); out.write(type); out.write(data);
        var crc = new CRC32(); crc.update(type); crc.update(data); out.writeInt((int) crc.getValue());
    }

    private static byte[] validBaselineJpeg() throws IOException {
        var out = new ByteArrayOutputStream();
        // SOI
        out.write(0xff); out.write(0xd8);
        // DQT (precision 0, id 0, 64 non-zero entries)
        out.write(0xff); out.write(0xdb); out.write(0x00); out.write(0x43); out.write(0x00);
        for (int i = 0; i < 64; i++) out.write(1);
        // SOF0 (8-bit, 1x1, 1 component id=1 sampling=1x1 q=0)
        out.write(new byte[]{(byte) 0xff, (byte) 0xc0, 0x00, 0x0b, 0x08, 0x00, 0x01, 0x00, 0x01, 0x01, 0x01, 0x11, 0x00});
        // DHT DC table 0 (1 symbol: 0)
        out.write(new byte[]{(byte) 0xff, (byte) 0xc4, 0x00, 0x14, 0x00,
                1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0});
        // DHT AC table 0 (1 symbol: EOB=0)
        out.write(new byte[]{(byte) 0xff, (byte) 0xc4, 0x00, 0x14, 0x10,
                1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0});
        // SOS (1 component id=1 DC=0 AC=0, Ss=0, Se=63, AhAl=0)
        out.write(new byte[]{(byte) 0xff, (byte) 0xda, 0x00, 0x08, 0x01, 0x01, 0x00, 0x00, 0x3f, 0x00});
        // Entropy payload (DC=0, AC=EOB, pad 1-bits) + EOI
        out.write(new byte[]{0x3f, (byte) 0xff, (byte) 0xd9});
        return out.toByteArray();
    }

    private static void writeString(DataOutputStream out, String value) throws IOException {
        if (value == null) { out.writeInt(-1); return; }
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        out.writeInt(bytes.length); out.write(bytes);
    }

    private static byte[] packSelection(ArchiveDocument.Streamed page) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(bytes)) {
            out.write(page.sourceDigest()); out.writeInt(page.document.index.bytes);
            out.writeByte(page.document.format.ordinal());
            writeString(out, page.location); writeString(out, page.charset); writeString(out, page.id);
            out.writeInt(page.html.length); out.write(page.html);
            out.writeInt(page.storedBytes); out.writeInt(page.resources.size());
            for (var part : page.resources) {
                writeString(out, part.mimeType); writeString(out, part.charset);
                writeString(out, part.location); writeString(out, part.id);
                out.writeInt(part.offset); out.writeInt(part.length);
                out.writeInt(part.width); out.writeInt(part.height);
            }
            int chunks = (page.storedBytes + ArchiveDocument.CHUNK_BYTES - 1) / ArchiveDocument.CHUNK_BYTES;
            for (int i = 0; i < chunks; i++) out.write(page.chunkDigest(i));
        }
        return bytes.toByteArray();
    }

    private static RawSavedPage.Frames framesFrom(byte[] spooled, Set<Integer> readLog) {
        return number -> {
            if (readLog != null) readLog.add(number);
            int start = number * ArchiveDocument.CHUNK_BYTES;
            if (number < 0 || start >= spooled.length) throw new IOException("Frame out of range");
            return Arrays.copyOfRange(spooled, start, Math.min(spooled.length, start + ArchiveDocument.CHUNK_BYTES));
        };
    }

    private static SelectedPostSource.Quarantine restoreViaLibrary(byte[] raw, int mib, Set<Integer> readLog) throws IOException {
        var snap = OwnedLibraryTest.selectionSnapshot(raw, mib);
        return SelectedPostSource.restore(snap.index(), snap.length(), snap.digest(),
                mib * 1024 * 1024, framesFrom(snap.spooled(), readLog), () -> true, () -> false);
    }

    private static boolean containsBytes(byte[] haystack, byte[] needle) {
        outer: for (int i = 0; i <= haystack.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) if (haystack[i + j] != needle[j]) continue outer;
            return true;
        }
        return false;
    }

    private static final class PaddedMhtStream extends InputStream {
        private final byte[] prefix, tail, padBlock;
        private int stage, offset, padRemaining;
        PaddedMhtStream(byte[] prefix, int totalBytes, byte[] tail, String padText) {
            this.prefix = prefix; this.tail = tail;
            this.padRemaining = totalBytes - prefix.length - tail.length;
            assertTrue("Total bytes smaller than prefix+tail", padRemaining >= 0);
            this.padBlock = padText.getBytes(StandardCharsets.US_ASCII);
        }
        @Override public int read() {
            byte[] one = new byte[1];
            return read(one, 0, 1) < 0 ? -1 : one[0] & 255;
        }
        @Override public int read(byte[] b, int off, int len) {
            if (len == 0) return 0;
            if (stage == 0) {
                int n = Math.min(len, prefix.length - offset);
                System.arraycopy(prefix, offset, b, off, n);
                offset += n;
                if (offset == prefix.length) { stage = 1; offset = 0; }
                return n;
            }
            if (stage == 1) {
                if (padRemaining == 0) { stage = 2; offset = 0; return read(b, off, len); }
                int want = Math.min(len, padRemaining);
                int written = 0;
                while (written < want) {
                    int n = Math.min(want - written, padBlock.length - offset);
                    System.arraycopy(padBlock, offset, b, off + written, n);
                    written += n;
                    offset = (offset + n) % padBlock.length;
                }
                padRemaining -= written;
                if (padRemaining == 0) { stage = 2; offset = 0; }
                return written;
            }
            if (stage == 2) {
                if (offset == tail.length) return -1;
                int n = Math.min(len, tail.length - offset);
                System.arraycopy(tail, offset, b, off, n);
                offset += n;
                return n;
            }
            return -1;
        }
    }

    @Test public void streamed64And128MiBMhtExtractsSmallPostWithoutRetainingWholeArchiveOrUnselectedBytes() throws Exception {
        byte[] selectedPng = exactPngBytes(40000, "PICKED_PNG");
        byte[] selectedJpeg = validBaselineJpeg();
        byte[] unselectedPng = exactPngBytes(40000, "UNSELECTED_PNG_SENTINEL");
        byte[] canonicalSmallPng = exactPngBytes(0, "");
        String fontSentinel = "UNSELECTED_FONT_SENTINEL_128MIB_\n";
        for (int mib : new int[]{64, 128}) {
            int totalBytes = mib * 1024 * 1024;
            byte[] prefix = ("MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=BIG\r\n\r\n"
                    + "--BIG\r\n" + root("<p>First selected paragraph</p><p>Second paragraph</p>"
                    + "<img src='cid:pick'><img src='https://saved.invalid/folder/pick.png'>"
                    + "<img src='cid:jpg'><img src='cid:unused'><video src='https://missing.invalid/v'>ignored</video>")
                    + "\r\n--BIG\r\n" + part("image/png", "<pick>", "pick.png", selectedPng)
                    + "\r\n--BIG\r\n" + part("image/jpeg", "<jpg>", "photo.jpg", selectedJpeg)
                    + "\r\n--BIG\r\n" + part("font/woff", "<pad>", null, new byte[0]).replace("Content-Transfer-Encoding: base64\r\n\r\n",
                    "Content-Transfer-Encoding: binary\r\n\r\n"))
                    .getBytes(StandardCharsets.US_ASCII);
            byte[] tail = ("\r\n--BIG\r\n" + part("image/png", "<unused>", "unused.png", unselectedPng)
                    + "\r\n--BIG--\r\n").getBytes(StandardCharsets.US_ASCII);
            var spooledOut = new ByteArrayOutputStream();
            var streamed = ArchiveDocument.streamSelection(
                    new PaddedMhtStream(prefix, totalBytes, tail, fontSentinel),
                    ArchiveTestLimits.profile(mib), totalBytes, spooledOut, () -> false);
            assertEquals(totalBytes, streamed.document.index.bytes);
            byte[] spooled = spooledOut.toByteArray();
            assertEquals(selectedPng.length + selectedJpeg.length + unselectedPng.length, spooled.length);
            byte[] index = packSelection(streamed);
            Set<Integer> readFrames = new HashSet<>();
            try (var source = SelectedPostSource.restore(index, totalBytes, streamed.sourceDigest(),
                    totalBytes, framesFrom(spooled, readFrames), () -> true, () -> false)) {
                assertThrows(IllegalStateException.class, source::original);
                assertTrue("Retained budget must stay small", source.retainedByteBudget() < 1024 * 1024);
                assertEquals(7, source.entries().size());
                // Opening source and draft must NOT read any spooled raster frame.
                var draft = new SelectedPostDraft(source, () -> false);
                assertTrue(readFrames.isEmpty());
                // Select paragraph, repeated PNG references, and JPEG; leave unselected PNG & paragraph #2 untouched.
                draft.addText(0, 0, "First selected paragraph".length());
                draft.addImage(2); // cid:pick
                draft.addImage(3); // https://saved.invalid/folder/pick.png (same part)
                draft.addImage(4); // cid:jpg
                draft.editText(0, "Edited small post");
                draft.move(3, 0); // JPEG first
                draft.remove(2); // Remove duplicate PNG occurrence
                draft.metadata("https://saved.invalid/post", "author", "2026");

                // Stream selected image bytes on demand in <= 32 KiB chunks.
                var snap = draft.snapshot();
                var copiedPng = new ByteArrayOutputStream();
                draft.copySource(snap, 2, (buf, off, len) -> {
                    assertTrue(len <= ArchiveDocument.CHUNK_BYTES);
                    copiedPng.write(buf, off, len);
                }, () -> false);
                assertArrayEquals(selectedPng, copiedPng.toByteArray());
                var copiedJpeg = new ByteArrayOutputStream();
                draft.copySource(snap, 0, (buf, off, len) -> {
                    assertTrue(len <= ArchiveDocument.CHUNK_BYTES);
                    copiedJpeg.write(buf, off, len);
                }, () -> false);
                assertArrayEquals(selectedJpeg, copiedJpeg.toByteArray());

                // Unselected PNG begins at frame 1 (offset 40000+selectedJpeg.length) and extends into frame 2;
                // frame 2 holds ONLY the unselected PNG and must never be read.
                int unselectedExclusiveFrame = (selectedPng.length + selectedJpeg.length + unselectedPng.length - 1) / ArchiveDocument.CHUNK_BYTES;
                assertFalse("Unselected image frame was read", readFrames.contains(unselectedExclusiveFrame));

                var decision = draft.freeze((idx, mimeType, bytes) -> SelectedPostCodec.png(1, 1, canonicalSmallPng));
                byte[] wire = decision.bytes();
                var decoded = SelectedPostCodec.decode(wire);
                assertEquals(3, decoded.getRecords().size());
                assertEquals("Edited small post", decoded.getRecords().get(1).getText());
                assertFalse(containsBytes(wire, "UNSELECTED_PNG_SENTINEL".getBytes(StandardCharsets.US_ASCII)));
                assertFalse(containsBytes(wire, "UNSELECTED_FONT_SENTINEL".getBytes(StandardCharsets.US_ASCII)));
                assertFalse(containsBytes(wire, "Second paragraph".getBytes(StandardCharsets.US_ASCII)));
                assertFalse(containsBytes(wire, "PICKED_PNG".getBytes(StandardCharsets.US_ASCII)));
                draft.close();
            }
        }
    }

    @Test public void streamedSelectionParityWithV12ReadOnSameArchive() throws Exception {
        byte[] png = exactPngBytes(0, "");
        byte[] jpeg = validBaselineJpeg();
        byte[] raw = mime(
                root("<p>Alpha\u202eBeta</p><img src='cid:p'><img src='https://saved.invalid/folder/j.jpg'>"
                        + "<img src='data:image/png;base64," + Base64.getEncoder().encodeToString(png) + "'>"
                        + "<img src='cid:bad'><video src='https://missing.invalid/v'>x</video><img src='missing.png'>"),
                part("image/png", "<p>", "p.png", png),
                part("image/jpeg", "<j>", "j.jpg", jpeg),
                part("image/png", "<bad>", "bad.png", IMAGE));
        try (var v12 = SelectedPostSource.read(raw, () -> false);
             var v13 = restoreViaLibrary(raw, 64, null)) {
            assertEquals(v12.format(), v13.format());
            assertEquals(v12.entries().size(), v13.entries().size());
            for (int i = 0; i < v12.entries().size(); i++) {
                var a = v12.entries().get(i); var b = v13.entries().get(i);
                assertEquals(a.text(), b.text());
                assertEquals(a.normalized(), b.normalized());
                if (i == 4) {
                    // Bad PNG is omitted during restore in v13 and during draft inspection in v12.
                    assertNull(b.part()); assertEquals(SelectedPostSource.Omission.UNSUPPORTED, b.omission());
                } else {
                    assertEquals(a.omission(), b.omission());
                    if (a.part() != null) {
                        assertEquals(a.part().ordinal(), b.part().ordinal());
                        assertEquals(a.part().mimeType(), b.part().mimeType());
                    }
                }
            }
            var d12 = new SelectedPostDraft(v12, () -> false);
            var d13 = new SelectedPostDraft(v13, () -> false);
            assertEquals(d12.candidates().size(), d13.candidates().size());
            for (int i = 0; i < d12.candidates().size(); i++) {
                var c12 = d12.candidates().get(i); var c13 = d13.candidates().get(i);
                assertEquals(c12.text(), c13.text());
                assertEquals(c12.image(), c13.image());
                assertEquals(c12.omission(), c13.omission());
                assertEquals(c12.width(), c13.width());
                assertEquals(c12.height(), c13.height());
            }
            d12.addText(0, 0, d12.candidates().get(0).text().length());
            d13.addText(0, 0, d13.candidates().get(0).text().length());
            d12.addImage(1); d13.addImage(1);
            d12.addImage(2); d13.addImage(2);
            d12.addImage(3); d13.addImage(3);
            assertArrayEquals(
                    d12.freeze((i, m, b) -> SelectedPostCodec.png(1, 1, png)).bytes(),
                    d13.freeze((i, m, b) -> SelectedPostCodec.png(1, 1, png)).bytes());
            d12.close(); d13.close();
        }
    }

    @Test public void omittedVideosAloneConsumeEverySelectionEntry() throws Exception {
        byte[] exact = mime(root("<video></video>".repeat(512)));
        byte[] over = mime(root("<video></video>".repeat(513)));
        for (int mib : new int[]{64, 128}) {
            try (var source = restoreViaLibrary(exact, mib, null)) {
                assertEquals(512, source.entries().size());
                for (var entry : source.entries())
                    assertEquals(SelectedPostSource.Omission.UNSUPPORTED, entry.omission());
            }
            var refusal = assertThrows(ArchiveDocument.Limit.class, () -> restoreViaLibrary(over, mib, null));
            assertEquals(ArchiveDocument.Limit.Kind.ITEMS, refusal.kind);
        }
    }

    @Test public void streamedSelectionAvoidsLegacyProcessingReservationForUnusedBodies() throws Exception {
        String[] parts = new String[11];
        parts[0] = "Content-Type: text/html; charset=UTF-8\r\nContent-Location: https://example.org/\r\n\r\n"
                + "<html><body><p>small</p></body></html>";
        String block = Base64.getMimeEncoder().encodeToString(new byte[1024 * 1024]);
        for (int i = 0; i < 10; i++)
            parts[i + 1] = "Content-Type: application/octet-stream\r\nContent-Location: https://example.org/" + i
                    + "\r\nContent-Transfer-Encoding: base64\r\n\r\n" + block;
        byte[] raw = mime(parts);
        assertEquals(14_350_462, raw.length);
        assertTrue(16L * 1024 * 1024 + 4L * raw.length > 64L * 1024 * 1024);
        try (var source = restoreViaLibrary(raw, 64, null)) {
            assertEquals(1, source.entries().size());
            assertEquals("small", source.entries().get(0).text());
            assertEquals(11, source.parts().size());
            for (var part : source.parts()) {
                assertFalse(part.stored());
                assertFalse(part.inMemory());
            }
            assertTrue(source.retainedByteBudget() < 1024 * 1024);
        }
    }

    @Test public void streamedSelectionBoundaries511To513EntriesAndOmissions() throws Exception {
        for (int count : new int[]{511, 512}) {
            byte[] textRaw = mime(root("<p>x</p>".repeat(count)));
            try (var q = restoreViaLibrary(textRaw, 64, null)) { assertEquals(count, q.entries().size()); }
            byte[] omitRaw = mime(root("<img src='https://missing.invalid/x'>".repeat(count)));
            try (var q = restoreViaLibrary(omitRaw, 64, null)) { assertEquals(count, q.entries().size()); }
        }
        var overText = assertThrows(ArchiveDocument.Limit.class,
                () -> restoreViaLibrary(mime(root("<p>x</p>".repeat(513))), 64, null));
        assertEquals(ArchiveDocument.Limit.Kind.ITEMS, overText.kind);
        var overOmit = assertThrows(ArchiveDocument.Limit.class,
                () -> restoreViaLibrary(mime(root("<img src='https://missing.invalid/x'>".repeat(513))), 64, null));
        assertEquals(ArchiveDocument.Limit.Kind.ITEMS, overOmit.kind);
    }

    private record BinaryPart(String mime, String id, String location, byte[] bytes) {}

    private static byte[] binaryMht(String rootHtml, BinaryPart... parts) throws IOException {
        var out = new ByteArrayOutputStream();
        out.write(("MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=S4B\r\n\r\n"
                + "--S4B\r\n" + root(rootHtml)).getBytes(StandardCharsets.US_ASCII));
        for (var p : parts) {
            var header = new StringBuilder("\r\n--S4B\r\nContent-Type: ").append(p.mime)
                    .append("\r\nContent-Transfer-Encoding: binary\r\n");
            if (p.id != null) header.append("Content-ID: ").append(p.id).append("\r\n");
            if (p.location != null) header.append("Content-Location: ").append(p.location).append("\r\n");
            header.append("\r\n");
            out.write(header.toString().getBytes(StandardCharsets.US_ASCII));
            out.write(p.bytes);
        }
        out.write("\r\n--S4B--\r\n".getBytes(StandardCharsets.US_ASCII));
        return out.toByteArray();
    }

    private static byte[] exactJpegBytes(int totalBytes) throws IOException {
        byte[] base = validBaselineJpeg();
        int pad = totalBytes - base.length;
        assertTrue("Target JPEG size too small", pad >= 4);
        var out = new ByteArrayOutputStream(totalBytes);
        out.write(base, 0, 2); // SOI
        byte[] fill = new byte[65533];
        Arrays.fill(fill, (byte) 'J');
        while (pad > 0) {
            int seg = pad <= 65537 ? pad : (pad - 65537 < 4 ? 65533 : 65537);
            int len = seg - 2;
            out.write(0xff); out.write(0xfe);
            out.write((len >> 8) & 0xff); out.write(len & 0xff);
            out.write(fill, 0, seg - 4);
            pad -= seg;
        }
        out.write(base, 2, base.length - 2);
        byte[] result = out.toByteArray();
        assertEquals(totalBytes, result.length);
        return result;
    }

    @Test public void streamedSelectionFourMiBRasterBoundariesAndUnreferencedOversizedImage() throws Exception {
        final int limit = SelectedPostSource.RASTER_BYTE_LIMIT;
        byte[] minus1Png = exactPngBytes(limit - 1, "BOUND_M1");
        byte[] exactPng = exactPngBytes(limit, "BOUND_4M");
        byte[] exactJpeg = exactJpegBytes(limit);
        byte[] overPng = exactPngBytes(limit + 1, "OVER_PNG");
        byte[] overJpeg = exactJpegBytes(limit + 1);
        byte[] smallPng = exactPngBytes(0, "");
        byte[] smallJpeg = validBaselineJpeg();

        // 4 MiB - 1 PNG (binary) and 4 MiB - 1 / exact 4 MiB PNG (Base64) succeed in streamed selection.
        byte[] minus1Raw = binaryMht("<p>ok</p><img src='cid:pic'>",
                new BinaryPart("image/png", "<pic>", "pic.png", minus1Png));
        try (var q = restoreViaLibrary(minus1Raw, 64, null)) {
            var d = new SelectedPostDraft(q, () -> false);
            d.addImage(1);
            var copied = new ByteArrayOutputStream(minus1Png.length);
            d.copySource(d.snapshot(), 0, (buf, off, len) -> {
                assertTrue(len <= ArchiveDocument.CHUNK_BYTES);
                copied.write(buf, off, len);
            }, () -> false);
            assertArrayEquals(minus1Png, copied.toByteArray());
            d.close();
        }
        for (byte[] b64Png : new byte[][]{minus1Png, exactPng}) {
            byte[] b64Raw = mime(root("<p>ok</p><img src='cid:pic'>"), part("image/png", "<pic>", "pic.png", b64Png));
            try (var q = restoreViaLibrary(b64Raw, 64, null)) {
                var d = new SelectedPostDraft(q, () -> false);
                d.addImage(1);
                var copied = new ByteArrayOutputStream(b64Png.length);
                d.copySource(d.snapshot(), 0, (buf, off, len) -> {
                    assertTrue(len <= ArchiveDocument.CHUNK_BYTES);
                    copied.write(buf, off, len);
                }, () -> false);
                assertArrayEquals(b64Png, copied.toByteArray());
                d.close();
            }
        }

        // Exact 4 MiB CID PNG + relative JPEG: paired ordinary 16 MiB and streamed on the exact same source.
        byte[] exactRaw = binaryMht("<p>ok</p><img src='cid:pic'><img src='photo.jpg'>",
                new BinaryPart("image/png", "<pic>", "pic.png", exactPng),
                new BinaryPart("image/jpeg", "<jpg>", "photo.jpg", exactJpeg));
        var exactSnap = OwnedLibraryTest.selectionSnapshot(exactRaw, 64);
        assertEquals(exactPng.length + exactJpeg.length, exactSnap.spooled().length);
        try (var ord = read(exactRaw);
             var str = SelectedPostSource.restore(exactSnap.index(), exactSnap.length(), exactSnap.digest(),
                     64 * 1024 * 1024, framesFrom(exactSnap.spooled(), null), () -> true, () -> false)) {
            for (var q : new SelectedPostSource.Quarantine[]{ord, str}) {
                var d = new SelectedPostDraft(q, () -> false);
                assertEquals(3, d.candidates().size());
                assertTrue(d.candidates().get(1).image());
                assertEquals("image/png", d.candidates().get(1).mime());
                assertTrue(d.candidates().get(2).image());
                assertEquals("image/jpeg", d.candidates().get(2).mime());
                d.addImage(1);
                d.addImage(2);
                var snap = d.snapshot();
                var copiedPng = new ByteArrayOutputStream(limit);
                d.copySource(snap, 0, (buf, off, len) -> {
                    assertTrue(len <= ArchiveDocument.CHUNK_BYTES);
                    copiedPng.write(buf, off, len);
                }, () -> false);
                assertArrayEquals(exactPng, copiedPng.toByteArray());
                var copiedJpeg = new ByteArrayOutputStream(limit);
                d.copySource(snap, 1, (buf, off, len) -> {
                    assertTrue(len <= ArchiveDocument.CHUNK_BYTES);
                    copiedJpeg.write(buf, off, len);
                }, () -> false);
                assertArrayEquals(exactJpeg, copiedJpeg.toByteArray());
                d.close();
            }
        }

        // Referenced 4 MiB + 1 CID PNG and relative JPEG: both ordinary 16 MiB and streamed refuse;
        // streamed spools zero bytes of the oversized raster.
        byte[] overCidPngRaw = binaryMht("<p>ok</p><img src='cid:big'>",
                new BinaryPart("image/png", "<big>", "big.png", overPng));
        byte[] overRelJpegRaw = binaryMht("<p>ok</p><img src='hero.jpg'>",
                new BinaryPart("image/jpeg", "<hero>", "hero.jpg", overJpeg));
        for (byte[] overRefRaw : new byte[][]{overCidPngRaw, overRelJpegRaw}) {
            assertThrows(ArchiveDocument.Limit.class, () -> read(overRefRaw));
            var refSnap = OwnedLibraryTest.selectionSnapshot(overRefRaw, 64);
            assertEquals(0, refSnap.spooled().length);
            var refused = assertThrows(ArchiveDocument.Limit.class, () -> SelectedPostSource.restore(
                    refSnap.index(), refSnap.length(), refSnap.digest(),
                    64 * 1024 * 1024, framesFrom(refSnap.spooled(), null), () -> true, () -> false));
            assertEquals(ArchiveDocument.Limit.Kind.STRUCTURE, refused.kind);
        }

        // Unrelated (CSS/srcset/template-only) 4 MiB + 1 PNG & JPEG + valid CID PNG and relative JPEG siblings
        // on the exact same source:
        // - ordinary 16 MiB still refuses (unchanged)
        // - Raw Mode.STORE still spools all four rasters (unchanged)
        // - streamed selection ignores unrelated oversized bodies (0 oversized bytes spooled), still counts them
        //   in whole-archive parts & decoded budget, and keeps both valid siblings usable.
        byte[] unrelatedRaw = binaryMht(
                "<style>.hero{background-image:url('css.jpg')}</style>"
                        + "<div style=\"background-image:url('css.jpg')\"></div>"
                        + "<template><img src='cid:srcset'><img src='css.jpg'></template>"
                        + "<p>Extractable text</p>"
                        + "<img src='cid:ok' srcset='srcset.png 2x'><img src='ok.jpg'>",
                new BinaryPart("image/png", "<srcset>", "srcset.png", overPng),
                new BinaryPart("image/jpeg", "<cssbg>", "css.jpg", overJpeg),
                new BinaryPart("image/png", "<ok>", "ok.png", smallPng),
                new BinaryPart("image/jpeg", "<okjpg>", "ok.jpg", smallJpeg));
        assertThrows(ArchiveDocument.Limit.class, () -> read(unrelatedRaw));
        var rawSpooled = new ByteArrayOutputStream();
        ArchiveDocument.stream(new java.io.ByteArrayInputStream(unrelatedRaw),
                ArchiveTestLimits.profile(64), unrelatedRaw.length, rawSpooled, () -> false);
        assertEquals(overPng.length + overJpeg.length + smallPng.length + smallJpeg.length, rawSpooled.size());
        // Unreferenced oversized bodies remain counted against whole-archive decoded byte budget.
        assertThrows(ArchiveDocument.Limit.class, () -> ArchiveDocument.streamSelection(
                new java.io.ByteArrayInputStream(unrelatedRaw), ArchiveTestLimits.profile(64),
                overPng.length + overJpeg.length, new ByteArrayOutputStream(), () -> false));
        var unrelSnap = OwnedLibraryTest.selectionSnapshot(unrelatedRaw, 64);
        assertEquals("Only valid siblings may be spooled; oversized rasters must not spool",
                smallPng.length + smallJpeg.length, unrelSnap.spooled().length);
        try (var q = SelectedPostSource.restore(unrelSnap.index(), unrelSnap.length(), unrelSnap.digest(),
                64 * 1024 * 1024, framesFrom(unrelSnap.spooled(), null), () -> true, () -> false)) {
            assertEquals("Extractable text", text(q));
            assertEquals(5, q.parts().size());
            assertEquals(limit + 1, q.parts().get(1).length());
            assertFalse(q.parts().get(1).stored());
            assertEquals(limit + 1, q.parts().get(2).length());
            assertFalse(q.parts().get(2).stored());
            var d = new SelectedPostDraft(q, () -> false);
            assertEquals(3, d.candidates().size());
            assertTrue(d.candidates().get(1).image());
            assertTrue(d.candidates().get(2).image());
            d.addImage(1);
            d.addImage(2);
            var s = d.snapshot();
            var gotPng = new ByteArrayOutputStream();
            d.copySource(s, 0, (buf, off, len) -> gotPng.write(buf, off, len), () -> false);
            assertArrayEquals(smallPng, gotPng.toByteArray());
            var gotJpeg = new ByteArrayOutputStream();
            d.copySource(s, 1, (buf, off, len) -> gotJpeg.write(buf, off, len), () -> false);
            assertArrayEquals(smallJpeg, gotJpeg.toByteArray());
            d.close();
        }

        // Malformed transfer tail past 4 MiB on an unreferenced oversized JPEG still fails whole-archive validation.
        var badTail = new ByteArrayOutputStream(5_600_000);
        badTail.write(("MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=S4B\r\n\r\n"
                + "--S4B\r\n" + root("<p>Extractable text</p>")
                + "\r\n--S4B\r\nContent-Type: image/jpeg\r\nContent-Transfer-Encoding: base64\r\n"
                + "Content-Location: badtail.jpg\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        byte[] b64Line = ("A".repeat(76) + "\r\n").getBytes(StandardCharsets.US_ASCII); // 57 decoded bytes/line
        for (int i = 0; i < 73_584; i++) badTail.write(b64Line); // 4,194,288 decoded bytes
        // +20 'A' (15 bytes) + "AAA=" (2 bytes) = 4,194,305 (4 MiB + 1), followed by illegal post-padding tail.
        badTail.write(("A".repeat(23) + "=AAAA\r\n--S4B--\r\n").getBytes(StandardCharsets.US_ASCII));
        byte[] badTailRaw = badTail.toByteArray();
        assertThrows(IOException.class, () -> ArchiveDocument.validateStream(
                new java.io.ByteArrayInputStream(badTailRaw), ArchiveTestLimits.profile(64),
                badTailRaw.length, () -> false));
        assertThrows(IOException.class, () -> ArchiveDocument.streamSelection(
                new java.io.ByteArrayInputStream(badTailRaw), ArchiveTestLimits.profile(64),
                badTailRaw.length, new ByteArrayOutputStream(), () -> false));
        assertThrows(IOException.class, () -> OwnedLibraryTest.selectionSnapshot(badTailRaw, 64));

        // Duplicate normalized locations involving an unreferenced 4 MiB + 1 JPEG still fail in selection.
        byte[] dupRaw = binaryMht("<p>Extractable text</p>",
                new BinaryPart("image/jpeg", "<dup1>", "dup.jpg", overJpeg),
                new BinaryPart("image/png", "<dup2>", "./dup.jpg", smallPng));
        assertThrows(ArchiveDocument.Limit.class, () -> read(dupRaw));
        var dupSnap = OwnedLibraryTest.selectionSnapshot(dupRaw, 64);
        assertEquals(smallPng.length, dupSnap.spooled().length);
        assertThrows(SelectedPostSource.SourceFormatException.class, () -> SelectedPostSource.restore(
                dupSnap.index(), dupSnap.length(), dupSnap.digest(),
                64 * 1024 * 1024, framesFrom(dupSnap.spooled(), null), () -> true, () -> false));
    }

    private static byte[] canonicalSizedPng(int idatBytes) throws IOException {
        var out = new ByteArrayOutputStream(idatBytes + 64);
        var d = new DataOutputStream(out);
        d.write(new byte[]{(byte) 137, 80, 78, 71, 13, 10, 26, 10});
        pngChunk(d, "IHDR", new byte[]{0, 0, 0, 1, 0, 0, 0, 1, 8, 6, 0, 0, 0});
        pngChunk(d, "IDAT", new byte[idatBytes]);
        pngChunk(d, "IEND", new byte[0]);
        return out.toByteArray();
    }

    @Test public void streamedSelectionRepeatedImageReferencesAndPackageOverflow() throws Exception {
        byte[] png = exactPngBytes(0, "");
        byte[] raw = mime(root("<img src='cid:pic'><img src='https://saved.invalid/folder/pic.png'>"
                + "<img src='cid:pic'><img src='cid:pic'><img src='cid:pic'>"),
                part("image/png", "<pic>", "pic.png", png));
        try (var q = restoreViaLibrary(raw, 64, null)) {
            var d = new SelectedPostDraft(q, () -> false);
            for (int i = 0; i < 5; i++) d.addImage(i);
            assertThrows(IllegalArgumentException.class, () -> d.addImage(0));
            // 5 derived images of ~3.5 MiB each exceed SelectedPostCodec.MAX_PACKAGE_BYTES (16 MiB).
            byte[] largeDerived = canonicalSizedPng(3_500_000);
            assertThrows(IllegalArgumentException.class,
                    () -> d.freeze((i, m, b) -> SelectedPostCodec.png(1, 1, largeDerived)));
            assertEquals(5, d.count());
            assertNull(d.decision());
            // Removing one brings the package under 16 MiB and succeeds.
            d.remove(4);
            var ok = d.freeze((i, m, b) -> SelectedPostCodec.png(1, 1, largeDerived));
            assertEquals(4, ok.envelope().getRecords().size());
            d.close();
        }
    }

    @Test public void streamedSelectionCancellationAndTamperedFramesFailClosed() throws Exception {
        byte[] png = exactPngBytes(40000, "FRAME");
        byte[] raw = mime(root("<p>Text</p><img src='cid:pic'>"), part("image/png", "<pic>", "pic.png", png));
        var snap = OwnedLibraryTest.selectionSnapshot(raw, 64);

        // Cancellation during restore.
        assertThrows(InterruptedIOException.class, () -> SelectedPostSource.restore(snap.index(), snap.length(),
                snap.digest(), 64 * 1024 * 1024, framesFrom(snap.spooled(), null), () -> true, () -> true));

        // Cancellation during mid-frame copySource.
        try (var q = SelectedPostSource.restore(snap.index(), snap.length(), snap.digest(),
                64 * 1024 * 1024, framesFrom(snap.spooled(), null), () -> true, () -> false)) {
            var d = new SelectedPostDraft(q, () -> false);
            d.addImage(1);
            var cancelAfterFirst = new AtomicBoolean();
            assertThrows(InterruptedIOException.class, () -> d.copySource(d.snapshot(), 0,
                    (buf, off, len) -> cancelAfterFirst.set(true), cancelAfterFirst::get));
            d.close();
        }

        // Tampered and truncated frame must fail SHA-256/length authentication before delivering bytes.
        for (int mode = 0; mode < 2; mode++) {
            int fault = mode;
            RawSavedPage.Frames bad = n -> {
                byte[] frame = framesFrom(snap.spooled(), null).read(n);
                if (fault == 0) { frame[0] ^= 1; return frame; }
                return Arrays.copyOf(frame, frame.length - 1);
            };
            try (var q = SelectedPostSource.restore(snap.index(), snap.length(), snap.digest(),
                    64 * 1024 * 1024, bad, () -> true, () -> false)) {
                var forwarded = new AtomicInteger();
                assertThrows(IOException.class, () -> q.copyPart(q.parts().get(1),
                        (buf, off, len) -> forwarded.addAndGet(len), () -> false));
                assertEquals(0, forwarded.get());
            }
        }

        // Stale alive supplier refuses copyPart; close rejects further access.
        var alive = new AtomicBoolean(true);
        var q = SelectedPostSource.restore(snap.index(), snap.length(), snap.digest(),
                64 * 1024 * 1024, framesFrom(snap.spooled(), null), alive::get, () -> false);
        alive.set(false);
        assertThrows(IOException.class, () -> q.copyPart(q.parts().get(1), (b, o, l) -> {}, () -> false));
        q.close();
        assertThrows(IllegalStateException.class, () -> q.copyPart(q.parts().get(1), (b, o, l) -> {}, () -> false));
        assertThrows(IllegalStateException.class, q::entries);
    }

    private static byte[] sizedDimensionPng(int width, int height) throws IOException {
        var idat = new ByteArrayOutputStream();
        try (var z = new DeflaterOutputStream(idat)) {
            byte[] row = new byte[1 + width * 4];
            for (int y = 0; y < height; y++) z.write(row);
        }
        byte[] idatBytes = idat.toByteArray();
        var out = new ByteArrayOutputStream(idatBytes.length + 64);
        var d = new DataOutputStream(out);
        d.write(new byte[]{(byte) 137, 80, 78, 71, 13, 10, 26, 10});
        var ihdr = new ByteArrayOutputStream(13);
        var h = new DataOutputStream(ihdr);
        h.writeInt(width); h.writeInt(height); h.write(new byte[]{8, 6, 0, 0, 0});
        pngChunk(d, "IHDR", ihdr.toByteArray());
        pngChunk(d, "IDAT", idatBytes);
        pngChunk(d, "IEND", new byte[0]);
        return out.toByteArray();
    }

    @Test public void copyPartStreamsBoundedScrubbedInlineChunksAndReadPartBytesSingleCopy() throws Exception {
        // Near-ceiling inline data: PNG (~1.43 MiB raw -> 2,000,000 base64 chars inside 2 MiB HTML limit),
        // well above the 512 KiB wire reservation.
        final int inlineBytes = 1_500_000;
        byte[] inlinePng = exactPngBytes(inlineBytes, "INLINE_BOUND");
        String dataUri = "data:image/png;base64," + Base64.getEncoder().encodeToString(inlinePng);
        byte[] inlineRaw = mime(root("<p>Inline</p><img src='" + dataUri + "'>"));

        // Verify both ordinary read() and streamed restore() stream inline images in <=32 KiB scrubbed chunks.
        for (boolean streamed : new boolean[]{false, true}) {
            try (var q = streamed ? restoreViaLibrary(inlineRaw, 64, null) : read(inlineRaw)) {
                var draft = new SelectedPostDraft(q, () -> false);
                draft.addImage(1);
                var assembled = new ByteArrayOutputStream(inlineBytes);
                var backing = new java.util.ArrayList<byte[]>();
                var chunks = new AtomicInteger();
                draft.copySource(draft.snapshot(), 0, (buf, off, len) -> {
                    assertTrue("Backing buffer must stay <= 32 KiB, got " + buf.length,
                            buf.length <= ArchiveDocument.CHUNK_BYTES);
                    assertTrue(len > 0 && len <= ArchiveDocument.CHUNK_BYTES);
                    backing.add(buf);
                    chunks.incrementAndGet();
                    assembled.write(buf, off, len);
                }, () -> false);
                assertTrue(chunks.get() >= inlineBytes / ArchiveDocument.CHUNK_BYTES);
                assertArrayEquals(inlinePng, assembled.toByteArray());
                for (byte[] b : backing) assertArrayEquals(new byte[b.length], b);

                // Mid-stream cancellation on inline image must scrub its bounded chunk buffer.
                var cancelled = new AtomicBoolean();
                var cancelBuf = new java.util.concurrent.atomic.AtomicReference<byte[]>();
                assertThrows(InterruptedIOException.class, () -> draft.copySource(draft.snapshot(), 0,
                        (buf, off, len) -> { cancelBuf.set(buf); cancelled.set(true); }, cancelled::get));
                assertNotNull(cancelBuf.get());
                assertTrue(cancelBuf.get().length <= ArchiveDocument.CHUNK_BYTES);
                assertArrayEquals(new byte[cancelBuf.get().length], cancelBuf.get());
                draft.close();
            }
        }

        // Ordinary 4 MiB withSource borrows a single 4 MiB copy and scrubs it on both success and failure.
        byte[] fourMibPng = exactPngBytes(SelectedPostSource.RASTER_BYTE_LIMIT, "ORD_4M");
        byte[] ordRaw = mime(root("<p>Four</p><img src='cid:big'>"), part("image/png", "<big>", "big.png", fourMibPng));
        try (var q = read(ordRaw)) {
            var draft = new SelectedPostDraft(q, () -> false);
            draft.addImage(1);
            var borrowedRef = new java.util.concurrent.atomic.AtomicReference<byte[]>();
            int observedLen = draft.withSource(draft.snapshot(), 0, (mimeType, w, h, borrowed) -> {
                assertEquals("image/png", mimeType);
                assertEquals(1, w); assertEquals(1, h);
                assertEquals(SelectedPostSource.RASTER_BYTE_LIMIT, borrowed.length);
                assertArrayEquals(fourMibPng, borrowed);
                borrowedRef.set(borrowed);
                return borrowed.length;
            });
            assertEquals(SelectedPostSource.RASTER_BYTE_LIMIT, observedLen);
            assertArrayEquals(new byte[SelectedPostSource.RASTER_BYTE_LIMIT], borrowedRef.get());

            var failRef = new java.util.concurrent.atomic.AtomicReference<byte[]>();
            assertThrows(IOException.class, () -> draft.withSource(draft.snapshot(), 0, (mimeType, w, h, borrowed) -> {
                failRef.set(borrowed);
                throw new IOException("consumer failed");
            }));
            assertArrayEquals(new byte[SelectedPostSource.RASTER_BYTE_LIMIT], failRef.get());
            draft.close();
        }
    }

    @Test public void streamedSelectionRejectsMalformedAndRepeatedMimeVersion() {
        String body = "Content-Type: multipart/related; boundary=MV\r\n\r\n"
                + "--MV\r\n" + root("<p>Hi</p>") + "\r\n--MV--\r\n";
        byte[] malformed = ("MIME-Version: 2.0\r\n" + body).getBytes(StandardCharsets.US_ASCII);
        byte[] repeated = ("MIME-Version: 1.0\r\nMIME-Version: 1.0\r\n" + body).getBytes(StandardCharsets.US_ASCII);
        var limits = ArchiveTestLimits.profile(64);
        for (byte[] wire : new byte[][]{malformed, repeated}) {
            assertThrows(IOException.class, () -> ArchiveDocument.validateStream(
                    new java.io.ByteArrayInputStream(wire), limits, wire.length, () -> false));
            assertThrows(IOException.class, () -> ArchiveDocument.streamSelection(
                    new java.io.ByteArrayInputStream(wire), limits, wire.length, new ByteArrayOutputStream(), () -> false));
        }
    }

    @Test public void streamedSelection4096DimensionAnd4MPixelEdges() throws Exception {
        byte[] w4096 = sizedDimensionPng(4096, 1);
        byte[] h4096 = sizedDimensionPng(1, 4096);
        byte[] px4m = sizedDimensionPng(2000, 2000);
        byte[] w4096Max = sizedDimensionPng(4096, 976); // 3,997,696 <= 4,000,000
        byte[] validRaw = mime(
                root("<p>Edges</p><img src='cid:w'><img src='cid:h'><img src='cid:p'><img src='cid:m'>"),
                part("image/png", "<w>", "w.png", w4096),
                part("image/png", "<h>", "h.png", h4096),
                part("image/png", "<p>", "p.png", px4m),
                part("image/png", "<m>", "m.png", w4096Max));
        try (var q = restoreViaLibrary(validRaw, 64, null)) {
            var d = new SelectedPostDraft(q, () -> false);
            assertEquals(5, d.candidates().size());
            assertTrue(d.candidates().get(1).image());
            assertEquals(4096, d.candidates().get(1).width()); assertEquals(1, d.candidates().get(1).height());
            assertTrue(d.candidates().get(2).image());
            assertEquals(1, d.candidates().get(2).width()); assertEquals(4096, d.candidates().get(2).height());
            assertTrue(d.candidates().get(3).image());
            assertEquals(2000, d.candidates().get(3).width()); assertEquals(2000, d.candidates().get(3).height());
            assertTrue(d.candidates().get(4).image());
            assertEquals(4096, d.candidates().get(4).width()); assertEquals(976, d.candidates().get(4).height());
            d.close();
        }

        // Over-dimension (4097) and over-pixel (4,002,000 / 4,001,792) PNGs are refused without spooling.
        byte[] w4097 = sizedDimensionPng(4097, 1);
        byte[] h4097 = sizedDimensionPng(1, 4097);
        byte[] pxOver = sizedDimensionPng(2001, 2000);
        byte[] w4096Over = sizedDimensionPng(4096, 977);
        byte[] overRaw = mime(
                root("<p>Only text</p><img src='cid:w'><img src='cid:h'><img src='cid:p'><img src='cid:m'>"),
                part("image/png", "<w>", "w.png", w4097),
                part("image/png", "<h>", "h.png", h4097),
                part("image/png", "<p>", "p.png", pxOver),
                part("image/png", "<m>", "m.png", w4096Over));
        var snap = OwnedLibraryTest.selectionSnapshot(overRaw, 64);
        assertEquals("Oversized dimension/pixel images must not spool to ARCHIVE_TEMPORARY", 0, snap.spooled().length);
        try (var q = SelectedPostSource.restore(snap.index(), snap.length(), snap.digest(),
                64 * 1024 * 1024, framesFrom(snap.spooled(), null), () -> true, () -> false)) {
            var d = new SelectedPostDraft(q, () -> false);
            assertEquals("Only text", d.candidates().get(0).text());
            for (int i = 1; i <= 4; i++) {
                assertFalse(d.candidates().get(i).image());
                assertEquals(SelectedPostSource.Omission.UNSUPPORTED, d.candidates().get(i).omission());
            }
            d.close();
        }
    }
}
