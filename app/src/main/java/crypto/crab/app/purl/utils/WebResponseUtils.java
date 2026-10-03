package crypto.crab.app.purl.utils;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import okhttp3.Headers;
import okhttp3.MediaType;
import okhttp3.Response;

/** Compatibility at the OkHttp-to-WebResourceResponse boundary. */
public final class WebResponseUtils {
    private static final Set<String> LIST_FIELDS = Set.of(
            "accept", "accept-ch", "accept-encoding", "accept-language", "accept-patch",
            "accept-post", "accept-ranges", "access-control-allow-headers",
            "access-control-allow-methods", "access-control-expose-headers", "allow",
            "cache-control", "connection", "content-encoding", "content-language", "content-security-policy",
            "content-security-policy-report-only", "link", "pragma", "proxy-authenticate",
            "referrer-policy", "server-timing", "trailer", "upgrade",
            "vary", "via", "warning", "www-authenticate");

    /** Android's response constructor excludes redirects and values outside these ranges. */
    public static boolean isSupportedStatus(final int code) {
        return (code >= 100 && code <= 299) || (code >= 400 && code <= 599);
    }

    public static final class ContentType {
        public final String mimeType;
        public final String charset;

        private ContentType(final String mimeType, final String charset) {
            this.mimeType = mimeType;
            this.charset = charset;
        }
    }

    /** Unspecified or invalid metadata stays unspecified; no body decoding happens here. */
    public static ContentType contentType(final String value) {
        if (value == null) return new ContentType(null, null);
        final var trimmed = value.trim();
        final var parsed = MediaType.parse(trimmed);
        if (parsed != null) {
            final var charset = parsed.charset();
            return new ContentType(parsed.type() + "/" + parsed.subtype(),
                    charset == null ? null : charset.name());
        }
        // A malformed parameter must not discard a valid MIME essence or invent a charset.
        final var separator = trimmed.indexOf(';');
        final var essence = separator < 0 ? null : MediaType.parse(trimmed.substring(0, separator).trim());
        return new ContentType(essence == null ? null : essence.type() + "/" + essence.subtype(), null);
    }

    public static void requireDecodedBody(final Response response) {
        final var network = response.networkResponse();
        // HEAD and 204 carry representation metadata but no response content to decode.
        // OkHttp correctly leaves its Content-Encoding header in place.
        if ("HEAD".equals(response.request().method()) || response.code() == 204) {
            if (network != null) requireSupportedTransferEncoding(network.headers());
            requireSupportedTransferEncoding(response.headers());
            return;
        }
        if (network != null) {
            // OkHttp 5.5 checks the last Content-Encoding value before its single gzip
            // decoder strips every coding header. Reject chains it could partly decode.
            final var codings = network.headers().values("Content-Encoding");
            if (codings.size() > 1 || (codings.size() == 1
                    && !codings.get(0).isEmpty()
                    && !codings.get(0).equalsIgnoreCase("identity")
                    && !codings.get(0).equalsIgnoreCase("gzip"))) {
                throw new IllegalArgumentException("Unsupported response content encoding");
            }
            requireSupportedTransferEncoding(network.headers());
        }
        requireDecodedBody(response.headers());
    }

    /** The WebView stream path requires decoded bytes, not an HTTP content-coded payload. */
    public static void requireDecodedBody(final Headers headers) {
        for (final var value : headers.values("Content-Encoding")) {
            if (!value.trim().isEmpty() && !value.trim().equalsIgnoreCase("identity")) {
                throw new IllegalArgumentException("Unsupported response content encoding");
            }
        }
        requireSupportedTransferEncoding(headers);
    }

    private static void requireSupportedTransferEncoding(final Headers headers) {
        final var values = headers.values("Transfer-Encoding");
        // OkHttp consumes ordinary chunk framing before exposing the body. Do not pretend
        // it has decoded other transfer codings or ambiguous repeated fields.
        if (!values.isEmpty() && (values.size() != 1 || !values.get(0).equalsIgnoreCase("chunked"))) {
            throw new IllegalArgumentException("Unsupported response transfer encoding");
        }
    }

    /** Converts metadata; callers must separately requireDecodedBody before stream delivery. */
    public static Map<String, String> responseHeaders(final Headers headers) {
        requireSupportedTransferEncoding(headers);
        final var result = new TreeMap<String, String>(String.CASE_INSENSITIVE_ORDER);
        for (final var name : headers.names()) {
            final var normalized = name.toLowerCase(Locale.ROOT);
            // RedirectCookieUtils owns individual, eligible top-level Set-Cookie writes.
            // WebView must not gain a second cookie-writing path from this lossy map.
            if (normalized.equals("set-cookie") || normalized.equals("set-cookie2")) continue;
            if (normalized.equals("transfer-encoding")) continue; // Already dechunked by OkHttp.
            final var values = headers.values(name);
            final var first = values.get(0);
            if (LIST_FIELDS.contains(normalized)) {
                result.put(name, String.join(", ", values));
            } else {
                // RFC 9110 section 5.3 permits comma combination only for list-valued fields.
                // Unknown repeated fields cannot be assumed to have that grammar. Collapse
                // exact duplicates, otherwise reject rather than silently lose a value.
                // This deliberately limits compatibility with unknown repeatable extensions.
                // Content-Type/Length/Location use this conservative rule too.
                for (final var value : values) {
                    if (!first.equals(value)) {
                        throw new IllegalArgumentException("Conflicting response header values");
                    }
                }
                result.put(name, first);
            }
        }
        return result;
    }

    /** HTTP/2 omits this metadata, but Android requires a nonblank ASCII phrase. */
    public static String reasonPhrase(final String phrase) {
        if (phrase == null || phrase.trim().isEmpty()) return "HTTP response";
        for (int i = 0; i < phrase.length(); i++) {
            if (phrase.charAt(i) > 0x7f) return "HTTP response";
        }
        return phrase;
    }

    private WebResponseUtils() { }
}
