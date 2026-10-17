package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.model.SelectedPostCodec;
import org.junit.Test;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicInteger;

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
}
