package crypto.crab.app.purl.utils;

import static org.junit.Assert.*;

import java.nio.charset.StandardCharsets;

import org.junit.Test;

import okhttp3.Headers;
import okio.Buffer;

public class WebRequestUtilsTest {
    private static final String URL = "https://fixture.purl.invalid/submit?keep=1";
    private static final Headers EMPTY_HEADERS = new Headers.Builder().build();

    @Test public void browserEncodingOffersAreRemovedSoOkHttpCanNegotiateAndDecodeGzip() {
        final var headers = new Headers.Builder().add("Accept-Encoding", "gzip, deflate, br")
                .add("accept-encoding", "zstd").add("Cookie", "session=kept")
                .add("Referer", "https://fixture.purl.invalid/").build();
        final var request = WebRequestUtils.build(URL, "GET", headers, null);
        assertTrue(request.headers("Accept-Encoding").isEmpty());
        assertEquals("session=kept", request.header("Cookie"));
        assertEquals("https://fixture.purl.invalid/", request.header("Referer"));
        assertEquals(2, headers.values("Accept-Encoding").size());
        assertNull(WebRequestUtils.build(URL, "GET", EMPTY_HEADERS, null).header("Accept-Encoding"));
    }

    @Test public void rangeRequestsDemandIdentityBecauseOkHttpDoesNotTransparentlyDecodeThem() {
        for (final var offered : new String[]{null, "gzip, br", "identity", "*"}) {
            final var builder = new Headers.Builder().add("rAnGe", "bytes=4-19");
            if (offered != null) builder.add("ACCEPT-ENCODING", offered);
            final var request = WebRequestUtils.build(URL, "GET", builder.build(), null);
            assertEquals("bytes=4-19", request.header("Range"));
            assertEquals(java.util.List.of("identity"), request.headers("Accept-Encoding"));
        }
    }

    @Test public void getAndHeadKeepTheirMethodsWithoutBodies() {
        for (final var method : new String[]{"GET", "HEAD"}) {
            for (final var captured : new String[]{null, "", "ignored capture"}) {
                final var request = WebRequestUtils.build(URL, method, EMPTY_HEADERS, captured);
                assertEquals(method, request.method());
                assertNull(request.body());
                assertEquals(URL, request.url().toString());
            }
        }
    }

    @Test public void capturedFormBodyKeepsEmptyValuesDuplicateOrderAndEscaping() throws Exception {
        final var headers = new Headers.Builder()
                .add("Content-Type", "application/x-www-form-urlencoded")
                .add("Cookie", "first=1").add("Cookie", "second=2")
                .add("Referer", "https://fixture.purl.invalid/form").build();
        final var captured = "empty=&dup=first&dup=second&encoded=a%2Bb+%26";
        final var request = WebRequestUtils.build(URL, "POST", headers, captured);
        final var buffer = new Buffer();
        request.body().writeTo(buffer);
        assertEquals("POST", request.method());
        assertEquals(headers, request.headers());
        assertEquals(captured, buffer.readUtf8());
    }

    @Test public void headerCaseAndQuotedCharsetControlExistingStringBodyEncoding() throws Exception {
        final var headers = new Headers.Builder()
                .add("CONTENT-TYPE", "text/plain; CHARSET=\"ISO-8859-1\"").build();
        for (final var method : new String[]{"POST", "PUT", "PATCH", "DELETE"}) {
            final var request = WebRequestUtils.build(URL, method, headers, "café");
            final var buffer = new Buffer();
            request.body().writeTo(buffer);
            assertEquals(method, request.method());
            assertArrayEquals("café".getBytes(StandardCharsets.ISO_8859_1), buffer.readByteArray());
        }
    }

    @Test public void explicitEmptyCaptureIsDifferentFromMissingCapture() throws Exception {
        for (final var method : new String[]{"POST", "PUT", "PATCH", "PROPPATCH", "REPORT"}) {
            assertThrows(IllegalArgumentException.class,
                    () -> WebRequestUtils.build(URL, method, EMPTY_HEADERS, null));
            final var request = WebRequestUtils.build(URL, method, EMPTY_HEADERS, "");
            assertEquals(method, request.method());
            assertNotNull(request.body());
            assertEquals(0, request.body().contentLength());
        }
    }

    @Test public void optionalBodyMethodsStayExactWithoutManufacturedBodies() {
        for (final var method : new String[]{"DELETE", "OPTIONS", "PROPFIND", "CUSTOM"}) {
            final var request = WebRequestUtils.build(URL, method, EMPTY_HEADERS, null);
            assertEquals(method, request.method());
            assertNull(request.body());
        }
    }

    @Test public void invalidConstructionDoesNotReturnDefaultGet() {
        assertThrows(IllegalArgumentException.class,
                () -> WebRequestUtils.build(URL, "", EMPTY_HEADERS, "captured"));
        assertThrows(IllegalArgumentException.class,
                () -> WebRequestUtils.build("not a URL", "POST", EMPTY_HEADERS, "captured"));
    }
}
