package crypto.crab.app.purl.utils;

import java.nio.charset.StandardCharsets;

import okhttp3.Headers;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;

/** Converts the inspector's captured request without changing its method on failure. */
public final class WebRequestUtils {
    public static Request build(final String url, final String method, final Headers headers,
                                final String capturedBody) {
        // The intercepted-response InputStream has no browser content-decoding stage. Let
        // OkHttp negotiate/decode gzip instead of forwarding the browser's codec list.
        final var transportHeaders = headers.newBuilder().removeAll("Accept-Encoding");
        // OkHttp deliberately disables transparent gzip for Range requests. Ask for uncoded
        // partial bytes; a server that ignores this is rejected at the response boundary.
        if (headers.get("Range") != null) transportHeaders.set("Accept-Encoding", "identity");
        RequestBody body = null;
        if (!"GET".equals(method) && !"HEAD".equals(method) && capturedBody != null) {
            final var contentType = headers.get("Content-Type");
            final var mediaType = contentType == null ? null : MediaType.parse(contentType);
            // Browser text capture represents UTF-8 bytes; a caller-supplied charset label
            // must not transcode or replace those already captured bytes.
            body = RequestBody.create(mediaType, capturedBody.getBytes(StandardCharsets.UTF_8));
        }
        // OkHttp rejects a missing body for methods which require one. Let that failure reach
        // the viewer's failure path instead of building the builder's default GET request.
        return new Request.Builder().url(url).headers(transportHeaders.build()).method(method, body).build();
    }

    private WebRequestUtils() { }
}
