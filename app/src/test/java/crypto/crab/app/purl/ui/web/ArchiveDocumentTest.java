package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;
import static crypto.crab.app.purl.ui.web.ArchiveLinksCorpus.*;

import org.junit.Test;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

public class ArchiveDocumentTest {
    private static final String ORIGIN = "https://saved.invalid/folder/page";
    private ArchiveDocument.Result parse(byte[] bytes) throws IOException {
        return ArchiveDocument.read(new ByteArrayInputStream(bytes), () -> false).index;
    }
    private ArchiveDocument.Result html(String html) throws IOException { return parse(archive(html, ORIGIN)); }

    @Test public void sourceCategoryUsesMainPartHostRatherThanBaseOrOutgoingLinks() throws Exception {
        final var onion = "https://pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion/page";
        final var html = "<base href='" + onion + "'><a href='https://site.i2p/'>Other network</a>";
        final var web = ArchiveDocument.read(new ByteArrayInputStream(archive(html, ORIGIN)), () -> false);
        assertEquals(crypto.crab.app.purl.utils.ViewerDestination.Kind.ORDINARY, web.sourceKind);
        // Source classification stays independent of the base used for relative link extraction.
        assertEquals("https://site.i2p/", web.index.links.get(0).url);
        final var hidden = ArchiveDocument.read(new ByteArrayInputStream(archive(html, onion)), () -> false);
        assertEquals(crypto.crab.app.purl.utils.ViewerDestination.Kind.ONION, hidden.sourceKind);
        final var i2p = ArchiveDocument.read(new ByteArrayInputStream(archive(html, "https://site.i2p/page")), () -> false);
        assertEquals(crypto.crab.app.purl.utils.ViewerDestination.Kind.UNSUPPORTED_I2P, i2p.sourceKind);
    }

    @Test public void missingAmbiguousOrDeceptiveSourceNeverBorrowsAResourceOrLinkOrigin() throws Exception {
        final var html = "<html><base href='https://site.i2p/'><a href='https://site.i2p/'>Link</a></html>";
        final var standalone = ArchiveDocument.read(new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8)), () -> false);
        assertEquals(crypto.crab.app.purl.utils.ViewerDestination.Kind.INVALID, standalone.sourceKind);
        final var missing = ArchiveDocument.read(new ByteArrayInputStream(multipart("",
                part("<root>", "page.html", html), part("<other>", "https://site.i2p/", "Other"))), () -> false);
        assertEquals(crypto.crab.app.purl.utils.ViewerDestination.Kind.INVALID, missing.sourceKind);
        final var deceptive = ArchiveDocument.read(new ByteArrayInputStream(archive(html,
                "https://web.invalid/site.i2p?source=https://site.i2p/#site.i2p")), () -> false);
        assertEquals(crypto.crab.app.purl.utils.ViewerDestination.Kind.ORDINARY, deceptive.sourceKind);
    }

    @Test public void sourceCategorySurvivesReopenOfTheSameImmutableBytesWithoutUrlRewriting() throws Exception {
        final var wire = archive("<p>Owned source</p>", "HtTpS://SITE.I2P.:443/page?x=%2f&x=2#part");
        final var original = wire.clone();
        for (int reopen = 0; reopen < 2; reopen++) {
            final var document = ArchiveDocument.read(new ByteArrayInputStream(wire), () -> false);
            assertEquals(crypto.crab.app.purl.utils.ViewerDestination.Kind.UNSUPPORTED_I2P, document.sourceKind);
            assertArrayEquals(original, wire);
        }
    }

    @Test public void rejectsDeclaredRootThatWebViewWouldNotDisplay() {
        assertThrows(IOException.class, () -> parse(multipart("; start=\"<root>\"",
                part("<frame>", ORIGIN, "<a href='/wrong'>Frame</a>"),
                part("<root>", ORIGIN + "/other", "<a href='/right'>Right</a>"))));
    }
    @Test public void defaultRootAndFirstBaseResolveWithoutFetching() throws Exception {
        var result = html("<base href='../other/'><base href='https://wrong.invalid/'>"
                + "<a href='x'>Relative</a><a href='//other.invalid/y'>Scheme relative</a>");
        assertEquals("https://saved.invalid/other/x", result.links.get(0).url);
        assertEquals("https://other.invalid/y", result.links.get(1).url);
    }
    @Test public void inertTemplateBaseCannotReplaceSavedDocumentOrigin() throws Exception {
        var result = html("<template><base href='https://template.invalid/'><a href='hidden'>Inert</a></template>"
                + "<a href='x'>Visible</a>");
        assertEquals(1, result.links.size());
        assertEquals("https://saved.invalid/folder/x", result.links.get(0).url);
        assertEquals(1, result.omitted);
    }
    @Test public void foreignBaseCannotReplaceFirstActiveHtmlBase() throws Exception {
        var result = html("<svg><base href='https://foreign.invalid/'/></svg>"
                + "<base href='https://active.invalid/'><base href='https://later.invalid/'><a href='x'>Visible</a>");
        assertEquals("https://active.invalid/x", result.links.get(0).url);
    }
    @Test public void foreignTemplateDoesNotMakeHtmlIntegrationPointInert() throws Exception {
        var result = html("<svg><template><foreignObject><base href='https://active.invalid/'><a href='x'>Active</a>"
                + "</foreignObject></template></svg><base href='https://later.invalid/'><a href='x'>Duplicate</a>");
        assertEquals(1, result.links.size());
        assertEquals("https://active.invalid/x", result.links.get(0).url);
        assertEquals(1, result.duplicates);
    }
    @Test public void anchorsExcludeFormsResourcesAndNonWebSchemes() throws Exception {
        var result = html("<form action='https://leak.invalid/'><button>Send</button></form>"
                + "<img src='https://image.invalid/'><meta http-equiv=refresh content='0;url=https://refresh.invalid/'>"
                + "<a href='javascript:evil()'>JS</a><a href='file:///secret'>File</a>"
                + "<a href='content://secret'>Provider</a><a href='intent:secret'>App</a>"
                + "<a href='data:text/html,x'>Data</a><a href='#part'>Local</a>"
                + "<a href='https://good.invalid/'>Good</a>");
        assertEquals(2, result.links.size()); assertEquals(5, result.omitted);
    }
    @Test public void preservesHiddenAndImageLinksAndExactDeduplication() throws Exception {
        var result = html("<a hidden href='/one?q=1'>Hidden</a><a href='/one?q=1'>Duplicate</a>"
                + "<a href='/one?q=2'><img alt='Picture'></a><a href='/one?q=2#x'>Fragment</a>");
        assertEquals(3, result.links.size()); assertEquals(1, result.duplicates);
        assertEquals("Hidden", result.links.get(0).label); assertEquals("Picture", result.links.get(1).label);
    }
    @Test public void missingOrUnsupportedBaseNeverBecomesCacheOrigin() throws Exception {
        var result = parse(archive("<a href='relative'>Omit</a><a href='https://good.invalid/'>Keep</a>", "file:///cache/a.mht"));
        assertEquals(1, result.links.size()); assertEquals(1, result.omitted);
        assertEquals(1, html("<base href='javascript:x'><a href='relative'>Omit</a>").omitted);
    }
    @Test public void rejectsCredentialsControlsBackslashesAndInvalidPercentEncoding() throws Exception {
        var result = html("<a href='https://user:secret@host.invalid/'>Credentials</a>"
                + "<a href='https://@host.invalid/'>Empty credentials</a><a href='https://host.invalid/%0a'>Control</a>"
                + "<a href='https:\\host.invalid/x'>Backslash</a><a href='https://host.invalid/%zz'>Bad</a>"
                + "<a href='https://host.invalid/has space'>Space</a>");
        assertTrue(result.links.isEmpty()); assertEquals(6, result.omitted);
    }
    @Test public void canonicalizesIdnIpv6AndPreservesEscapedQuery() throws Exception {
        var result = html("<a href='https://bücher.invalid/a?q=%20'>IDN</a><a href='http://[::1]:8123/x'>IPv6</a>");
        assertEquals("https://xn--bcher-kva.invalid/a?q=%20", result.links.get(0).url);
        assertEquals("http://[::1]:8123/x", result.links.get(1).url);
    }
    @Test public void actualSavedWebViewArchiveSupportsMetaCharsetAndQuotedPrintable() throws Exception {
        try (var input = getClass().getResourceAsStream("/p034/webview-synthetic.mht")) {
            assertNotNull(input);
            var result = ArchiveDocument.read(input, () -> false).index;
            assertEquals(1, result.links.size()); assertEquals(2, result.parts);
            assertEquals("https://archive-probe.invalid/89fd1a0ca9e441648b420c69f73ed5fa?value=SYNTHETIC", result.links.get(0).url);
        }
    }
    @Test public void quotedPrintableCharsetAndEntityDecoding() throws Exception {
        String part = "Content-Type: text/html; charset=windows-1252\r\nContent-Transfer-Encoding: quoted-printable\r\n"
                + "Content-Location: " + ORIGIN + "\r\n\r\n<a href=3D\"/caf=E9?q=3D1&amp;x=3D2\">Caf=E9</a>";
        var result = parse(multipart("", part));
        assertEquals("Café", result.links.get(0).label);
        assertEquals("https://saved.invalid/caf%C3%A9?q=1&x=2", result.links.get(0).url);
    }
    @Test public void noscriptSnapshotsRemainAcceptedWithoutAnUntrustedIndex() throws Exception {
        for (String base : new String[]{"<svg><base href='https://wrong.invalid/'/></svg>",
                "<base href='https://legitimate.invalid/'>"}) {
            var document = ArchiveDocument.read(new ByteArrayInputStream(archive("<noscript>" + base
                    + "</noscript><base href='https://right.invalid/'><a href='x'>Visible</a>", ORIGIN)), () -> false);
            assertEquals(ArchiveDocument.Format.MHT, document.format);
            assertEquals(ArchiveDocument.IndexState.UNAVAILABLE, document.index.state);
            assertTrue(document.index.links.isEmpty());
        }
    }
    @Test public void legacyQueriesOmitUnknownBytesButPreserveEstablishedComponents() throws Exception {
        var result = legacy("<a href='?q=café'>Omit</a><a href='?q=&#x1F600;'>Unmappable</a>"
                + "<a href='?q=cafe'>ASCII</a><a href='?q=caf%E9'>Escaped</a>"
                + "<a href='/café?q=1'>Path</a>");
        assertEquals(ArchiveDocument.IndexState.READY, result.state);
        assertEquals(2, result.omitted); assertEquals(3, result.links.size());
        assertEquals(ORIGIN + "?q=cafe", result.links.get(0).url);
        assertEquals(ORIGIN + "?q=caf%E9", result.links.get(1).url);
        assertEquals("https://saved.invalid/caf%C3%A9?q=1", result.links.get(2).url);
        assertEquals(ORIGIN + "?q=caf%C3%A9", html("<a href='?q=café'>UTF8</a>").links.get(0).url);
    }
    @Test public void unsafeLegacyBaseNeverFallsBackToSavedOrigin() throws Exception {
        var result = legacy("<base href='https://other.invalid/folder/?q=café'>"
                + "<a href='#part'>Unknown query</a><a href='next'>Unknown base</a>"
                + "<a href='https://safe.invalid/?q=caf%E9'>Absolute</a>");
        assertEquals(2, result.omitted); assertEquals(1, result.links.size());
        assertEquals("https://safe.invalid/?q=caf%E9", result.links.get(0).url);
        assertEquals("https://other.invalid/folder/?q=caf%E9#part", legacy(
                "<base href='https://other.invalid/folder/?q=caf%E9'><a href='#part'>Safe base</a>").links.get(0).url);
    }
    private ArchiveDocument.Result legacy(String body) throws IOException {
        String part = "Content-Type: text/html; charset=windows-1252\r\nContent-Location: " + ORIGIN
                + "\r\nContent-Transfer-Encoding: base64\r\n\r\n"
                + java.util.Base64.getEncoder().encodeToString(body.getBytes(java.nio.charset.Charset.forName("windows-1252")));
        return parse(multipart("", part));
    }
    @Test public void hostlessAbsoluteReferencesCannotChooseAnotherOrigin() throws Exception {
        var result = html("<a href='https:target.invalid'>Opaque</a><a href='https:/target.invalid'>No authority</a>"
                + "<a href='https://safe.invalid/absolute'>Canonical</a><a href='//safe.invalid/relative'>Scheme relative</a>");
        assertEquals(2, result.omitted); assertEquals(2, result.links.size());
        assertEquals("https://safe.invalid/absolute", result.links.get(0).url);
        assertEquals("https://safe.invalid/relative", result.links.get(1).url);
        assertEquals(1, legacy("<a href='https:target.invalid?q=café'>Opaque query</a>").omitted);
        var unsafeBase = html("<base href='https:/target.invalid/'><a href='x'>No fallback</a>");
        assertTrue(unsafeBase.links.isEmpty()); assertEquals(1, unsafeBase.omitted);
    }
    @Test public void rejectsAmbiguousOrMissingRoots() {
        String one = part("<same>", ORIGIN, "<a href='/a'>A</a>");
        assertThrows(IOException.class, () -> parse(multipart("", one, one)));
        assertThrows(IOException.class, () -> parse(multipart("; start=\"<missing>\"", one)));
        assertThrows(IOException.class, () -> parse(multipart("; start=\"<same>\"; start=\"<other>\"", one)));
        assertThrows(IOException.class, () -> parse(multipart("", "Content-Type: image/png\r\n\r\nx", one)));
    }
    @Test public void rejectsNestedMalformedAndDuplicateMetadata() throws Exception {
        assertThrows(IOException.class, () -> parse(multipart("", "Content-Type: multipart/related; boundary=inner\r\n\r\n--inner--")));
        assertThrows(IOException.class, () -> parse("not HTML or MIME".getBytes(StandardCharsets.UTF_8)));
        assertThrows(IOException.class, () -> parse(multipart("", "Content-Type: text/html\r\n" + part("<root>", ORIGIN, "x"))));
        assertEquals(ArchiveDocument.IndexState.UNAVAILABLE, html("<meta charset='windows-1252'><a href='/a'>A</a>").state);
    }
    @Test public void byteAndPartBudgetsRejectRatherThanTruncate() {
        assertThrows(IOException.class, () -> parse(new byte[ArchiveDocument.INPUT_LIMIT + 1]));
        assertThrows(IOException.class, () -> html("x".repeat(ArchiveDocument.HTML_LIMIT + 1)));
        String[] parts = new String[ArchiveDocument.PART_LIMIT + 1];
        for (int i = 0; i < parts.length; i++) parts[i] = part("<" + i + ">", ORIGIN + i, "x");
        assertThrows(IOException.class, () -> parse(multipart("", parts)));
    }
    @Test public void structureAndAnchorBudgetsLimitIndexWhileHeaderLimitsRejectImport() throws Exception {
        assertEquals(ArchiveDocument.IndexState.LIMITED, html("<div>".repeat(150) + "x" + "</div>".repeat(150)).state);
        assertEquals(ArchiveDocument.IndexState.LIMITED, html("<a href='/a'>x</a>".repeat(513)).state);
        assertThrows(IOException.class, () -> parse(multipart("", "X-Long: " + "a".repeat(9000) + "\r\n" + part("<root>", ORIGIN, "x"))));
    }
    @Test public void htmlIsByteClassifiedAndResolvesOnlyKnownBases() throws Exception {
        var doc = ArchiveDocument.read(new ByteArrayInputStream(("<!doctype html><html>"
                + "<a href='relative'>Unknown</a><a href='https://good.invalid/'>Known</a></html>")
                .getBytes(StandardCharsets.UTF_8)), () -> false);
        assertEquals(ArchiveDocument.Format.HTML, doc.format);
        assertEquals(1, doc.index.links.size());
        assertEquals(1, doc.index.omitted);
        assertEquals(ArchiveDocument.IndexState.READY, doc.index.state);
        assertThrows(IOException.class, () -> parse("%PDF-1.0".getBytes(StandardCharsets.UTF_8)));
    }
    @Test public void fragmentsAreOnlineDestinationsAndHtmlBaseCanChangeTheirPage() throws Exception {
        var links = html("<base href='https://other.invalid/a?q=2'><a href='#part'>Section</a>"
                + "<a href='https://other.invalid/a?q=2#part'>Duplicate</a>").links;
        assertEquals(1, links.size());
        assertEquals("https://other.invalid/a?q=2#part", links.get(0).url);
    }
    @Test public void largestSupportedHtmlWithManyImplicitElementsHasLimitedIndex() throws Exception {
        String body = "<!doctype html><html><body>" + "<p>".repeat((ArchiveDocument.HTML_LIMIT - 64) / 3);
        var document = ArchiveDocument.read(new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8)), () -> false);
        assertEquals(ArchiveDocument.Format.HTML, document.format);
        assertEquals(ArchiveDocument.IndexState.LIMITED, document.index.state);
        assertTrue(document.index.links.isEmpty());
    }
    @Test public void cancellationBeforeAndDuringParsingPublishesNothing() {
        byte[] bytes = archive("<a href='/a'>A</a>", ORIGIN);
        assertThrows(InterruptedIOException.class, () -> ArchiveDocument.read(new ByteArrayInputStream(bytes), () -> true));
        var checks = new AtomicInteger();
        assertThrows(InterruptedIOException.class, () -> ArchiveDocument.read(new ByteArrayInputStream(bytes), () -> checks.incrementAndGet() > 8));
        assertTrue(checks.get() > 8);
    }
    private static final String ONION = "pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion";
    @Test public void originalAbsoluteAndSchemeRelativeAuthoritiesCannotBecomeHiddenAliases() throws Exception {
        String encoded = "%70" + ONION.substring(1);
        String unicodeSuffix = ONION.replace(".onion", ".\uff4f\uff4e\uff49\uff4f\uff4e");
        var result = html("<a href='http://" + encoded + "/'>Encoded</a>"
                + "<a href='//" + encoded + "/'>Relative encoded</a>"
                + "<a href='http://" + unicodeSuffix + "/'>Unicode suffix</a>"
                + "<a href='//" + ONION.replace(".onion", "\u3002onion") + "/'>Unicode dot</a>"
                + "<a href='https://%73aved.invalid/'>Ordinary host escape</a>");
        assertTrue(result.links.isEmpty()); assertEquals(5, result.omitted);
    }
    @Test public void invalidSavedOriginAndFirstBaseNeverAuthorizeRelativeLinks() throws Exception {
        String encoded = "%70" + ONION.substring(1);
        var origin = parse(archive("<a href='relative'>Unknown</a><a href='https://good.invalid/'>Absolute</a>",
                "http://" + encoded + "/saved"));
        assertEquals(1, origin.links.size()); assertEquals(1, origin.omitted);
        var base = html("<base href='//" + encoded + "/'><a href='relative'>Unknown</a>"
                + "<a href='http://" + ONION + "/known'>Known</a>");
        assertEquals(1, base.links.size()); assertEquals(1, base.omitted);
        assertEquals("http://" + ONION + "/known", base.links.get(0).url);
    }
    @Test public void localIndexPreservesValidOnionI2pIdnAndEscapedNonHostBytes() throws Exception {
        var result = html("<a href='http://" + ONION + "/a%2Fb?q=%70#part'>Onion</a>"
                + "<a href='//example.i2p/a%2Fb?q=%70#part'>Unsupported local entry</a>"
                + "<a href='https://bücher.invalid/a%2Fb?q=%70#part'>IDN</a>"
                + "<a href='?q=%70#part'>Query-only</a>");
        assertEquals(4, result.links.size()); assertEquals(0, result.omitted);
        assertEquals("http://" + ONION + "/a%2Fb?q=%70#part", result.links.get(0).url);
        assertEquals("https://example.i2p/a%2Fb?q=%70#part", result.links.get(1).url);
        assertEquals("https://xn--bcher-kva.invalid/a%2Fb?q=%70#part", result.links.get(2).url);
        assertEquals("https://saved.invalid/folder/page?q=%70#part", result.links.get(3).url);
    }

}
