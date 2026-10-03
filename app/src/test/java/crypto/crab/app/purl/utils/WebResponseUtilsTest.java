package crypto.crab.app.purl.utils;

import static org.junit.Assert.*;

import org.junit.Test;

import okhttp3.Headers;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;

public class WebResponseUtilsTest {
    @Test public void statusCodesMatchTheWebResourceResponseRanges() {
        for (final var code : new int[]{100, 101, 199, 200, 206, 299, 400, 404, 418, 422, 451, 500, 599}) {
            assertTrue("Should pass through " + code, WebResponseUtils.isSupportedStatus(code));
        }
        for (final var code : new int[]{Integer.MIN_VALUE, -1, 0, 99, 300, 301, 304, 308, 399, 600, Integer.MAX_VALUE}) {
            assertFalse("Cannot construct platform response " + code, WebResponseUtils.isSupportedStatus(code));
        }
    }

    @Test public void mediaTypesUseCaseInsensitiveQuotedCharsetAndIgnoreOtherParameters() {
        final var parsed = WebResponseUtils.contentType(
                " Text/Plain; profile=\"value;with=separators\"; ChArSeT=\"iso-8859-1\" ");
        assertEquals("text/plain", parsed.mimeType);
        assertEquals("ISO-8859-1", parsed.charset);
        assertEquals("UTF-8", WebResponseUtils.contentType("text/html; charset=utf-8").charset);
    }

    @Test public void missingCharsetStaysUnspecifiedIncludingBinaryContent() {
        for (final var mime : new String[]{"text/html", "application/octet-stream", "image/png"}) {
            final var parsed = WebResponseUtils.contentType(mime);
            assertEquals(mime, parsed.mimeType);
            assertNull(parsed.charset);
        }
        assertNull(WebResponseUtils.contentType("application/json; profile=\"charset=utf-8\"").charset);
    }

    @Test public void invalidCharsetAndMalformedParametersPreserveValidEssenceOnly() {
        for (final var value : new String[]{"text/plain; charset=", "text/plain; charset=\"\"",
                "text/plain; charset=unsupported-purl-charset", "text/plain; charset=\"invalid charset\"",
                "text/plain; charset=\"UTF-8", "text/plain; malformed", "text/plain; charset=UTF-8; broken"}) {
            final var parsed = WebResponseUtils.contentType(value);
            assertEquals(value, "text/plain", parsed.mimeType);
            assertNull(value, parsed.charset);
        }
    }

    @Test public void absentAndUnparseableMimeNeverInventHtmlOrUtf8() {
        for (final var value : new String[]{null, "", " ", "not-a-mime", "/", "text/", "; charset=UTF-8",
                "bad type/plain; charset=UTF-8"}) {
            final var parsed = WebResponseUtils.contentType(value);
            assertNull(value, parsed.mimeType);
            assertNull(value, parsed.charset);
        }
    }

    @Test public void repeatedListFieldsAreCommaCombinedInOccurrenceOrder() {
        final var headers = new Headers.Builder()
                .add("Cache-Control", "no-cache").add("cache-control", "max-age=0")
                .add("Vary", "Accept-Encoding").add("VARY", "Origin")
                .add("Link", "</first>; rel=preload").add("link", "</second>; rel=stylesheet")
                .add("Content-Security-Policy", "default-src 'self'")
                .add("content-security-policy", "script-src 'none'")
                .add("Content-Security-Policy-Report-Only", "default-src 'none'")
                .add("content-security-policy-report-only", "img-src 'self'")
                .add("WWW-Authenticate", "Basic realm=\"one\"")
                .add("www-authenticate", "Bearer realm=\"two\"")
                .add("Accept-Ranges", "bytes").add("accept-ranges", "custom-unit")
                .add("Warning", "199 fixture \"first\"").add("warning", "299 fixture \"second\"")
                .build();
        final var result = WebResponseUtils.responseHeaders(headers);
        assertEquals(8, result.size());
        assertEquals("no-cache, max-age=0", result.get("Cache-Control"));
        assertEquals("Accept-Encoding, Origin", result.get("vary"));
        assertEquals("</first>; rel=preload, </second>; rel=stylesheet", result.get("link"));
        assertEquals("default-src 'self', script-src 'none'", result.get("content-security-policy"));
        assertEquals("default-src 'none', img-src 'self'", result.get("content-security-policy-report-only"));
        assertEquals("Basic realm=\"one\", Bearer realm=\"two\"", result.get("www-authenticate"));
        assertEquals("bytes, custom-unit", result.get("accept-ranges"));
        assertEquals("199 fixture \"first\", 299 fixture \"second\"", result.get("warning"));
    }

    @Test public void cookiesAreOmittedWithoutChangingTheOriginalHeaderLines() {
        final var headers = new Headers.Builder()
                .add("Set-Cookie", "first=1; Expires=Wed, 09 Jun 2027 10:18:14 GMT; Path=/")
                .add("set-cookie", "second=2; Secure; HttpOnly")
                .add("Set-Cookie2", "obsolete=3; Version=1")
                .add("Content-Type", "text/plain; charset=ISO-8859-1").build();
        final var result = WebResponseUtils.responseHeaders(headers);
        assertEquals(1, result.size());
        assertFalse(result.containsKey("Set-Cookie"));
        assertFalse(result.containsKey("Set-Cookie2"));
        assertEquals(2, headers.values("Set-Cookie").size());
        assertEquals("second=2; Secure; HttpOnly", headers.values("Set-Cookie").get(1));
        assertEquals("text/plain; charset=ISO-8859-1", result.get("Content-Type"));
    }

    @Test public void singletonAndUnknownRepeatedFieldsRejectConflicts() {
        for (final var name : new String[]{"Content-Type", "Content-Length", "Location",
                "Access-Control-Allow-Origin", "X-Unknown-Extension"}) {
            final var headers = new Headers.Builder().add(name, "first").add(name, "second").build();
            assertThrows(name, IllegalArgumentException.class, () -> WebResponseUtils.responseHeaders(headers));
        }
    }

    @Test public void singletonAndUnknownExactDuplicatesCollapseWithoutAddingSeparators() {
        final var headers = new Headers.Builder()
                .add("Content-Type", "text/plain; charset=utf-8").add("content-type", "text/plain; charset=utf-8")
                .add("Content-Length", "123").add("content-length", "123")
                .add("Location", "/destination").add("location", "/destination")
                .add("X-Unknown-Extension", "opaque;a,b").add("x-unknown-extension", "opaque;a,b")
                .build();
        final var result = WebResponseUtils.responseHeaders(headers);
        assertEquals(4, result.size());
        assertEquals("text/plain; charset=utf-8", result.get("Content-Type"));
        assertEquals("123", result.get("Content-Length"));
        assertEquals("/destination", result.get("Location"));
        assertEquals("opaque;a,b", result.get("X-Unknown-Extension"));
    }

    @Test public void contentCodingMetadataRetainsEveryLayerInApplicationOrder() {
        final var single = new Headers.Builder().add("Content-Encoding", "gzip").build();
        assertEquals("gzip", WebResponseUtils.responseHeaders(single).get("Content-Encoding"));
        final var doubled = single.newBuilder().add("content-encoding", "gzip").build();
        assertEquals("gzip, gzip", WebResponseUtils.responseHeaders(doubled).get("Content-Encoding"));
        final var mixed = single.newBuilder().add("content-encoding", "br").build();
        assertEquals("gzip, br", WebResponseUtils.responseHeaders(mixed).get("Content-Encoding"));
    }

    @Test public void undecodedContentCodingsAreRejectedInsteadOfHandedToTheRenderer() {
        for (final var coding : new String[]{"gzip", "br", "deflate", "zstd", "gzip, gzip", "identity, gzip"}) {
            final var headers = new Headers.Builder().add("Content-Encoding", coding).build();
            assertThrows(coding, IllegalArgumentException.class, () -> WebResponseUtils.requireDecodedBody(headers));
        }
        // A final identity field must not hide an earlier coding.
        final var repeated = new Headers.Builder().add("Content-Encoding", "gzip")
                .add("content-encoding", "identity").build();
        assertThrows(IllegalArgumentException.class, () -> WebResponseUtils.requireDecodedBody(repeated));
        WebResponseUtils.requireDecodedBody(new Headers.Builder().build());
        for (final var identity : new String[]{"", "identity", "IDENTITY"}) {
            WebResponseUtils.requireDecodedBody(new Headers.Builder().add("Content-Encoding", identity).build());
        }
    }

    @Test public void consumedChunkFramingIsOmittedAndUnsupportedTransferCodingsAreRejected() {
        for (final var chunked : new String[]{"chunked", "Chunked"}) {
            final var headers = new Headers.Builder().add("Transfer-Encoding", chunked)
                    .add("Content-Type", "text/plain").build();
            WebResponseUtils.requireDecodedBody(headers);
            final var mapped = WebResponseUtils.responseHeaders(headers);
            assertFalse(mapped.containsKey("Transfer-Encoding"));
            assertEquals("text/plain", mapped.get("Content-Type"));
        }
        for (final var coding : new String[]{"", "identity", "gzip", "gzip, chunked", "chunked, chunked"}) {
            final var headers = new Headers.Builder().add("Transfer-Encoding", coding).build();
            assertThrows(coding, IllegalArgumentException.class, () -> WebResponseUtils.requireDecodedBody(headers));
            assertThrows(coding, IllegalArgumentException.class, () -> WebResponseUtils.responseHeaders(headers));
        }
        final var repeated = new Headers.Builder().add("Transfer-Encoding", "chunked")
                .add("transfer-encoding", "chunked").build();
        assertThrows(IllegalArgumentException.class, () -> WebResponseUtils.requireDecodedBody(repeated));
        assertThrows(IllegalArgumentException.class, () -> WebResponseUtils.responseHeaders(repeated));
    }

    @Test public void originalNetworkCodingChainsCannotHideBehindOkHttpStrippedHeaders() {
        for (final var first : new String[]{"gzip", "br", "identity"}) {
            final var network = responseBuilder().addHeader("Content-Encoding", first)
                    .addHeader("Content-Encoding", "gzip").build();
            final var response = responseBuilder().networkResponse(network).build();
            assertTrue(response.headers("Content-Encoding").isEmpty());
            assertThrows(IllegalArgumentException.class, () -> WebResponseUtils.requireDecodedBody(response));
        }
        for (final var coding : new String[]{"gzip, gzip", "br, gzip", "br", "deflate"}) {
            final var network = responseBuilder().addHeader("Content-Encoding", coding).build();
            final var response = responseBuilder().networkResponse(network).build();
            assertThrows(IllegalArgumentException.class, () -> WebResponseUtils.requireDecodedBody(response));
        }
    }

    @Test public void singleNetworkGzipIsAcceptedOnlyAfterItsCodingHeaderHasBeenRemoved() {
        final var network = responseBuilder().addHeader("Content-Encoding", "gzip").build();
        final var decoded = responseBuilder().networkResponse(network).build();
        WebResponseUtils.requireDecodedBody(decoded);
        final var stillEncoded = decoded.newBuilder().addHeader("Content-Encoding", "gzip").build();
        assertThrows(IllegalArgumentException.class, () -> WebResponseUtils.requireDecodedBody(stillEncoded));
        WebResponseUtils.requireDecodedBody(responseBuilder().build());
        WebResponseUtils.requireDecodedBody(responseBuilder()
                .networkResponse(responseBuilder().addHeader("Content-Encoding", "identity").build()).build());
    }

    @Test public void originalUnsupportedTransferCodingCannotHideBehindCleanResponseHeaders() {
        final var network = responseBuilder().addHeader("Transfer-Encoding", "gzip, chunked").build();
        final var response = responseBuilder().networkResponse(network).build();
        assertThrows(IllegalArgumentException.class, () -> WebResponseUtils.requireDecodedBody(response));
    }

    @Test public void headKeepsCodingMetadataWithoutRequiringANonexistentBodyToBeDecoded() {
        final var head = new Request.Builder().url("https://fixture.purl.invalid/").head().build();
        for (final var coding : new String[]{"gzip", "gzip, gzip", "br"}) {
            final var network = responseBuilder().request(head).addHeader("Content-Encoding", coding).build();
            final var response = network.newBuilder().networkResponse(network).build();
            WebResponseUtils.requireDecodedBody(response);
            assertEquals(coding, WebResponseUtils.responseHeaders(response.headers()).get("Content-Encoding"));
            final var get = response.newBuilder().request(head.newBuilder().get().build()).build();
            assertThrows(IllegalArgumentException.class, () -> WebResponseUtils.requireDecodedBody(get));
        }
        final var invalidTransfer = responseBuilder().request(head).header("Transfer-Encoding", "gzip, chunked").build();
        assertThrows(IllegalArgumentException.class, () -> WebResponseUtils.requireDecodedBody(invalidTransfer));
    }

    @Test public void noContentKeepsRepresentationMetadataAndContentBearingResponsesStillRejectIt() {
        for (final String coding : new String[]{"gzip", "br", "gzip, gzip"}) {
            final var network = responseBuilder().code(204).addHeader("Content-Encoding", coding).build();
            final var response = network.newBuilder().networkResponse(network).build();
            assertNull(response.header("Content-Length"));
            assertNull(response.header("Transfer-Encoding"));
            WebResponseUtils.requireDecodedBody(response);
            assertEquals(coding, WebResponseUtils.responseHeaders(response.headers()).get("Content-Encoding"));
            assertThrows(IllegalArgumentException.class,
                    () -> WebResponseUtils.requireDecodedBody(response.newBuilder().code(200).build()));
        }
    }

    private static Response.Builder responseBuilder() {
        // OkHttp 5.5 uses an empty non-null body by default, including support responses.
        return new Response.Builder().request(new Request.Builder().url("https://fixture.purl.invalid/").build())
                .protocol(Protocol.HTTP_1_1).code(200).message("OK");
    }

    @Test public void missingAndBlankPhrasesHaveNonblankAsciiFallback() {
        for (final String phrase : new String[]{null, "", " ", "\t\r\n"}) {
            assertEquals("HTTP response", WebResponseUtils.reasonPhrase(phrase));
        }
    }

    @Test public void nonAsciiPhrasesHaveFallbackIncludingUnicodeWhitespaceAndSurrogates() {
        for (final var phrase : new String[]{"Přijato", "\u00a0", "OK\u0080", "\ud83d\ude00", "\ud800"}) {
            assertEquals("HTTP response", WebResponseUtils.reasonPhrase(phrase));
        }
    }

    @Test public void validPhrasesArePreservedWithoutImplyingSuccess() {
        for (final var phrase : new String[]{"OK", "Not Found", "Internal Server Error", " custom phrase "}) {
            assertEquals(phrase, WebResponseUtils.reasonPhrase(phrase));
        }
    }
}
