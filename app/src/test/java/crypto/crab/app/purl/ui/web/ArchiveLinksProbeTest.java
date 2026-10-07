package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;
import static crypto.crab.app.purl.ui.web.ArchiveLinksCorpus.*;

import org.junit.Test;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

public class ArchiveLinksProbeTest {
    private static final String ORIGIN = "https://saved.invalid/folder/page";
    private ArchiveLinksProbe.Result parse(byte[] bytes) throws IOException {
        return ArchiveLinksProbe.extract(new ByteArrayInputStream(bytes), () -> false);
    }
    private ArchiveLinksProbe.Result html(String html) throws IOException { return parse(archive(html, ORIGIN)); }

    @Test public void choosesExplicitRootNotFirstHtml() throws Exception {
        var result = parse(multipart("; start=\"<root>\"",
                part("<frame>", ORIGIN, "<a href='/wrong'>Frame</a>"),
                part("<root>", ORIGIN, "<a href='/right?q=1&amp;q=2#part'>Right</a>")));
        assertEquals(1, result.links.size());
        assertEquals("https://saved.invalid/right?q=1&q=2#part", result.links.get(0).url);
    }
    @Test public void defaultRootAndFirstBaseResolveWithoutFetching() throws Exception {
        var result = html("<base href='../other/'><base href='https://wrong.invalid/'>"
                + "<a href='x'>Relative</a><a href='//other.invalid/y'>Scheme relative</a>");
        assertEquals("https://saved.invalid/other/x", result.links.get(0).url);
        assertEquals("https://other.invalid/y", result.links.get(1).url);
    }
    @Test public void anchorsExcludeFormsResourcesAndNonWebSchemes() throws Exception {
        var result = html("<form action='https://leak.invalid/'><button>Send</button></form>"
                + "<img src='https://image.invalid/'><meta http-equiv=refresh content='0;url=https://refresh.invalid/'>"
                + "<a href='javascript:evil()'>JS</a><a href='file:///secret'>File</a>"
                + "<a href='content://secret'>Provider</a><a href='intent:secret'>App</a>"
                + "<a href='data:text/html,x'>Data</a><a href='#part'>Local</a>"
                + "<a href='https://good.invalid/'>Good</a>");
        assertEquals(1, result.links.size()); assertEquals(6, result.omitted);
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
            var result = ArchiveLinksProbe.extract(input, () -> false);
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
    @Test public void rejectsAmbiguousOrMissingRoots() {
        String one = part("<same>", ORIGIN, "<a href='/a'>A</a>");
        assertThrows(IOException.class, () -> parse(multipart("", one, one)));
        assertThrows(IOException.class, () -> parse(multipart("; start=\"<missing>\"", one)));
        assertThrows(IOException.class, () -> parse(multipart("; start=\"<same>\"; start=\"<other>\"", one)));
        assertThrows(IOException.class, () -> parse(multipart("", "Content-Type: image/png\r\n\r\nx", one)));
    }
    @Test public void rejectsNestedMalformedAndDuplicateMetadata() {
        assertThrows(IOException.class, () -> parse(multipart("", "Content-Type: multipart/related; boundary=inner\r\n\r\n--inner--")));
        assertThrows(IOException.class, () -> parse("<html>not MIME</html>".getBytes(StandardCharsets.UTF_8)));
        assertThrows(IOException.class, () -> parse(multipart("", "Content-Type: text/html\r\n" + part("<root>", ORIGIN, "x"))));
        assertThrows(IOException.class, () -> html("<meta charset='windows-1252'><a href='/a'>A</a>"));
    }
    @Test public void byteAndPartBudgetsRejectRatherThanTruncate() {
        assertThrows(IOException.class, () -> parse(new byte[ArchiveLinksProbe.INPUT_LIMIT + 1]));
        assertThrows(IOException.class, () -> html("x".repeat(ArchiveLinksProbe.HTML_LIMIT + 1)));
        String[] parts = new String[65];
        for (int i = 0; i < parts.length; i++) parts[i] = part("<" + i + ">", ORIGIN, "x");
        assertThrows(IOException.class, () -> parse(multipart("", parts)));
    }
    @Test public void structureAnchorAndHeaderBudgetsReject() {
        assertThrows(IOException.class, () -> html("<div>".repeat(150) + "x" + "</div>".repeat(150)));
        assertThrows(IOException.class, () -> html("<a href='/a'>x</a>".repeat(129)));
        assertThrows(IOException.class, () -> parse(multipart("", "X-Long: " + "a".repeat(9000) + "\r\n" + part("<root>", ORIGIN, "x"))));
    }
    @Test public void cancellationBeforeAndDuringParsingPublishesNothing() {
        byte[] bytes = archive("<a href='/a'>A</a>", ORIGIN);
        assertThrows(InterruptedIOException.class, () -> ArchiveLinksProbe.extract(new ByteArrayInputStream(bytes), () -> true));
        var checks = new AtomicInteger();
        assertThrows(InterruptedIOException.class, () -> ArchiveLinksProbe.extract(new ByteArrayInputStream(bytes), () -> checks.incrementAndGet() > 8));
        assertTrue(checks.get() > 8);
    }
}
