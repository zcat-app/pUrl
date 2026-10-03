package crypto.crab.app.purl.utils;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;

import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.Response;

/** Per-call redirect state; use in a network interceptor, before and after each exchange. */
public final class RedirectReferrerPolicy {
    private static final List<String> POLICIES = List.of("no-referrer", "no-referrer-when-downgrade",
            "same-origin", "origin", "strict-origin", "origin-when-cross-origin",
            "strict-origin-when-cross-origin", "unsafe-url");

    // WebView exposes the header, not its source document's policy. Preserve its
    // existing disclosure until a redirect supplies an explicit recognized policy.
    private String policy = "";
    private String pendingPolicy;
    private HttpUrl pendingTarget;
    private HttpUrl transmittedReferrer;
    private boolean followedRedirect;

    public Request apply(final Request hop, final boolean firstExchange) {
        if (firstExchange) {
            transmittedReferrer = parseReferrer(hop);
            return hop;
        }
        final boolean redirect = pendingTarget != null && pendingTarget.equals(hop.url().newBuilder().fragment(null).build());
        if (redirect) {
            policy = pendingPolicy;
            followedRedirect = true;
        }
        pendingTarget = null;
        pendingPolicy = null;
        if (!followedRedirect || policy.isEmpty()) {
            // Do not normalize or restrict headers before any explicit redirect policy.
            // Connection retries and 401/407/408/421/503 follow-ups are not redirects.
            transmittedReferrer = parseReferrer(hop);
            return hop;
        }
        // RetryAndFollowUpInterceptor reconstructs requests from pre-network-interceptor
        // headers. Never trust that inherited value to restore already removed details.
        // An absent, malformed or repeated header also cannot gain referrer authority.
        if (parseReferrer(hop) == null) transmittedReferrer = null;
        if (redirect) transmittedReferrer = filter(transmittedReferrer, hop.url(), policy);
        final var builder = hop.newBuilder().removeHeader("Referer");
        if (transmittedReferrer != null) builder.header("Referer", transmittedReferrer.toString());
        return builder.build();
    }

    public void onResponse(final Response response) {
        pendingTarget = null;
        pendingPolicy = null;
        // These are the redirect codes followed by the pinned OkHttp 5.5 client.
        final int code = response.code();
        if (code != 300 && code != 301 && code != 302 && code != 303 && code != 307 && code != 308) return;
        final var location = response.header("Location");
        if (location == null) return;
        pendingTarget = response.request().url().resolve(location);
        if (pendingTarget == null) return;
        pendingTarget = pendingTarget.newBuilder().fragment(null).build();
        pendingPolicy = policy;
        // Referrer Policy sections 8.1–8.2: last recognized token wins; an absent
        // or entirely unknown header preserves the preceding policy. Values are
        // the case-sensitive ReferrerPolicy enum; header names are case-insensitive.
        for (final var header : response.headers("Referrer-Policy")) {
            for (final var token : header.split(",", -1)) {
                final var candidate = token.trim();
                if (POLICIES.contains(candidate)) pendingPolicy = candidate;
            }
        }
    }

    private static HttpUrl filter(final HttpUrl source, final HttpUrl target, final String policy) {
        if (source == null || policy.equals("no-referrer")) return null;
        final boolean sameOrigin = source.scheme().equals(target.scheme())
                && source.host().equals(target.host()) && source.port() == target.port();
        // Deliberately stricter than potentially-trustworthy localhost exceptions:
        // HTTPS to any HTTP address counts as a downgrade in this adapter.
        final boolean downgrade = source.isHttps() && !target.isHttps();
        switch (policy) {
            case "same-origin": return sameOrigin ? source : null;
            case "origin": return origin(source);
            case "strict-origin": return downgrade ? null : origin(source);
            case "origin-when-cross-origin": return sameOrigin ? source : origin(source);
            case "strict-origin-when-cross-origin":
                return sameOrigin ? source : downgrade ? null : origin(source);
            case "no-referrer-when-downgrade": return downgrade ? null : source;
            case "":
            case "unsafe-url": return source;
            default: throw new IllegalStateException("Unrecognized referrer policy");
        }
    }

    private static HttpUrl parseReferrer(final Request request) {
        final var values = request.headers("Referer");
        if (values.size() != 1) return null;
        final var value = values.get(0);
        // Reject list-like/ambiguous serialization rather than salvaging one URL.
        if (value.indexOf(',') >= 0 || value.indexOf('\\') >= 0) return null;
        try {
            final var uri = new URI(value);
            if (uri.getHost() == null || !("http".equalsIgnoreCase(uri.getScheme())
                    || "https".equalsIgnoreCase(uri.getScheme()))) return null;
            final var parsed = HttpUrl.get(value).newBuilder()
                    .username("").password("").fragment(null).build();
            // Referrer Policy section 8.3 also limits serialized URL length.
            return parsed.toString().length() > 4096 ? origin(parsed) : parsed;
        } catch (URISyntaxException | IllegalArgumentException invalid) {
            return null;
        }
    }

    private static HttpUrl origin(final HttpUrl source) {
        return source.newBuilder().encodedPath("/").query(null).fragment(null).build();
    }
}
