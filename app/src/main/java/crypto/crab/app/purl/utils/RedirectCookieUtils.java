package crypto.crab.app.purl.utils;

import android.webkit.CookieManager;

import java.io.IOException;
import java.net.ProtocolException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

import okhttp3.Call;
import okhttp3.Cookie;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;

/** Scopes redirected credentials and referrers, optionally accepting original-site page cookies. */
public final class RedirectCookieUtils {
    public static Call createCall(final OkHttpClient selectedClient, final Request original) {
        return createCall(selectedClient, original, () -> { });
    }

    public static Call createCall(final OkHttpClient selectedClient, final Request original,
                                  final Runnable onCookiesBlocked) {
        final var firstExchange = new AtomicBoolean(true);
        final var referrer = new RedirectReferrerPolicy();
        // A network interceptor runs for each redirect hop. An application interceptor
        // would see only the initial call. newBuilder shares transport resources and
        // retains the selected proxy; the caller continues to gate the original client.
        return selectedClient.newBuilder().addNetworkInterceptor(chain -> {
            final boolean first = firstExchange.getAndSet(false);
            final var request = referrer.apply(forHop(original, chain.request(), first,
                    url -> CookieManager.getInstance().getCookie(url), onCookiesBlocked), first);
            final var response = chain.proceed(request);
            referrer.onResponse(response);
            return response;
        }).build().newCall(original);
    }

    /** Only top-level requests may establish new cookie authority during this call. */
    public static Call createCall(final OkHttpClient selectedClient, final Request original,
                                  final boolean topLevel, final Runnable onCookiesBlocked,
                                  final Runnable onIssuedCookieUsed) {
        if (!topLevel) return createCall(selectedClient, original, onCookiesBlocked);
        final var session = new Session(original);
        final var referrer = new RedirectReferrerPolicy();
        final var firstExchange = new AtomicBoolean(true);
        return selectedClient.newBuilder().addNetworkInterceptor(chain -> {
            final boolean first = firstExchange.getAndSet(false);
            final var request = referrer.apply(session.forHop(chain.request(), first,
                    url -> CookieManager.getInstance().getCookie(url), onCookiesBlocked, onIssuedCookieUsed), first);
            final var response = chain.proceed(request);
            try {
                referrer.onResponse(response);
                if (sameOrigin(original.url(), response.request().url())) {
                    final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
                    for (final var header : response.headers("Set-Cookie")) {
                        final var cookie = unambiguousCookie(response.request().url(), header);
                        final var pair = responsePair(header);
                        // Ambiguous serialization never becomes redirect authority. CookieManager
                        // remains responsible for browser acceptance, including cookie prefixes.
                        if (cookie != null && pair != null
                                && ResponseCookieStore.store(response.request().url().toString(), header, deadline)) {
                            session.accept(cookie, pair);
                        }
                    }
                }
                return response;
            } catch (IOException | RuntimeException error) {
                response.close();
                // ProtocolException is deliberately non-retryable in OkHttp: a storage
                // failure must not replay the request or an already completed write.
                final var failure = new ProtocolException("Response cookie storage unavailable");
                failure.initCause(error);
                throw failure;
            }
        }).build().newCall(original);
    }

    static boolean sameOrigin(final HttpUrl first, final HttpUrl second) {
        return first.scheme().equals(second.scheme()) && first.host().equals(second.host())
                && first.port() == second.port();
    }

    static Cookie unambiguousCookie(final HttpUrl url, final String header) {
        final var seen = new java.util.HashSet<String>();
        final var pieces = header.split(";", -1);
        for (int i = 1; i < pieces.length; i++) {
            final var name = trimWhitespace(pieces[i].split("=", 2)[0]).toLowerCase(java.util.Locale.ROOT);
            // Browser and OkHttp parsers can disagree about duplicate attributes.
            // Partitioned storage needs a browser context this request does not have.
            if (name.equals("partitioned")) return null;
            if (List.of("domain", "path", "secure", "httponly", "max-age", "expires", "samesite")
                    .contains(name) && !seen.add(name)) return null;
        }
        return Cookie.parse(url, header);
    }

    private static String responsePair(final String header) {
        final var pair = trimWhitespace(header.split(";", 2)[0]);
        final var parsed = parse(List.of(pair));
        return parsed != null && parsed.size() == 1 ? parsed.get(0) : null;
    }

    /** Per-call metadata, never a mirror of the global browser cookie store. */
    static final class Session {
        private final Request original;
        private final List<String> originalPairs;
        private final List<String> retiredNames = new ArrayList<>();
        private final LinkedHashMap<String, IssuedCookie> issued = new LinkedHashMap<>();
        private final List<IssuedCookie> lastIssuedSent = new ArrayList<>();

        Session(final Request original) {
            this.original = original;
            originalPairs = parse(original.headers("Cookie"));
        }

        void accept(final Cookie cookie, final String pair) {
            // Cookie identity does not include hostOnly, Secure, or value. A deletion
            // replaces the same identity but remains expired and cannot be sent.
            issued.put(cookie.name() + "\n" + cookie.domain() + "\n" + cookie.path(),
                    new IssuedCookie(cookie, pair));
            // The initial Cookie header carries no scope metadata. Retire that
            // name conservatively when the new scope covers its original URL;
            // otherwise a destination-only old value could resurrect a deletion.
            if (cookie.matches(original.url())) retiredNames.add(cookie.name());
        }

        Request forHop(final Request hop, final boolean firstExchange,
                       final Function<String, String> cookiesForUrl,
                       final Runnable onBlocked, final Runnable onUsed) {
            if (firstExchange) return hop;
            final var authorizedOriginal = new ArrayList<String>();
            if (originalPairs != null) {
                for (final var pair : originalPairs) {
                    if (!retiredNames.contains(pair.substring(0, pair.indexOf('=')))) authorizedOriginal.add(pair);
                }
            }
            final var kept = new ArrayList<String>();
            int originalKept = 0;
            boolean used = false;
            final var sentIssued = new ArrayList<IssuedCookie>();
            final long now = System.currentTimeMillis();
            if (sameOrigin(original.url(), hop.url())) {
                final var target = cookiesForUrl.apply(hop.url().toString());
                final var eligible = parse(target == null ? List.of() : List.of(target));
                if (eligible != null) {
                    final var counts = new HashMap<String, Integer>();
                    for (final var pair : eligible) counts.merge(pair, 1, Integer::sum);
                    for (final var pair : authorizedOriginal) {
                        if (take(counts, pair)) { kept.add(pair); originalKept++; }
                    }
                    for (final var entry : issued.values()) {
                        if (entry.cookie.expiresAt() > now && entry.cookie.matches(hop.url())
                                && take(counts, entry.pair)) {
                            kept.add(entry.pair);
                            used = true;
                            sentIssued.add(entry);
                        }
                    }
                    // Browser path precedence matters for equal names. Use its
                    // occurrence order only after authority has selected the pairs.
                    final var remaining = new ArrayList<>(kept);
                    kept.clear();
                    for (final var pair : eligible) {
                        if (remaining.remove(pair)) kept.add(pair);
                    }
                }
            }
            boolean issuedBlocked = false;
            for (final var previous : lastIssuedSent) {
                if (issued.containsValue(previous) && previous.cookie.expiresAt() > now
                        && !sentIssued.contains(previous)) issuedBlocked = true;
            }
            lastIssuedSent.clear();
            lastIssuedSent.addAll(sentIssued);
            final var builder = hop.newBuilder().removeHeader("Cookie");
            if (!kept.isEmpty()) builder.header("Cookie", String.join("; ", kept));
            if (originalKept < authorizedOriginal.size() || issuedBlocked
                    || (originalPairs == null && containsCookieAssignment(original.headers("Cookie")))) onBlocked.run();
            if (used) onUsed.run();
            return builder.build();
        }

        private static boolean take(final HashMap<String, Integer> counts, final String pair) {
            final int count = counts.getOrDefault(pair, 0);
            if (count == 0) return false;
            counts.put(pair, count - 1);
            return true;
        }
    }

    private static final class IssuedCookie {
        final Cookie cookie;
        final String pair;
        IssuedCookie(final Cookie cookie, final String pair) { this.cookie = cookie; this.pair = pair; }
    }

    static Request forHop(final Request original, final Request hop, final boolean firstExchange,
                          final Function<String, String> cookiesForUrl, final Runnable onCookiesBlocked) {
        if (firstExchange) return hop;
        final var originalHeaders = original.headers("Cookie");
        final var originalPairs = parse(originalHeaders);
        final var kept = new ArrayList<String>();
        if (originalPairs != null && !originalPairs.isEmpty()
                && original.url().scheme().equals(hop.url().scheme())
                && original.url().host().equals(hop.url().host())
                && original.url().port() == hop.url().port()) {
            final var target = cookiesForUrl.apply(hop.url().toString());
            final var eligible = parse(target == null ? List.of() : List.of(target));
            if (eligible != null) {
                final var counts = new HashMap<String, Integer>();
                for (final var pair : eligible) counts.merge(pair, 1, Integer::sum);
                for (final var pair : originalPairs) {
                    final int count = counts.getOrDefault(pair, 0);
                    if (count > 0) {
                        kept.add(pair);
                        counts.put(pair, count - 1);
                    }
                }
            }
        }
        final var builder = hop.newBuilder().removeHeader("Cookie");
        if (!kept.isEmpty()) builder.header("Cookie", String.join("; ", kept));
        final var result = builder.build();
        final boolean removed = originalPairs != null ? kept.size() < originalPairs.size()
                : containsCookieAssignment(originalHeaders);
        if (removed) onCookiesBlocked.run();
        return result;
    }

    // This parses Cookie occurrences, not Set-Cookie metadata. Ambiguous legacy
    // serialization is rejected as a whole; there is no raw-header fallback.
    private static List<String> parse(final List<String> headers) {
        final var result = new ArrayList<String>();
        for (final var header : headers) {
            if (trimWhitespace(header).isEmpty()) continue;
            for (final var piece : header.split(";", -1)) {
                final var pair = trimWhitespace(piece);
                final int equals = pair.indexOf('=');
                if (equals <= 0 || !validName(pair.substring(0, equals))) return null;
                var value = pair.substring(equals + 1);
                if (value.startsWith("\"")) {
                    if (value.length() < 2 || !value.endsWith("\"")) return null;
                    value = value.substring(1, value.length() - 1);
                }
                for (int i = 0; i < value.length(); i++) {
                    final char c = value.charAt(i);
                    if (c < 0x21 || c > 0x7e || c == '"' || c == ',' || c == ';' || c == '\\') return null;
                }
                result.add(pair);
            }
        }
        return result;
    }

    private static String trimWhitespace(final String value) {
        int start = 0, end = value.length();
        while (start < end && (value.charAt(start) == ' ' || value.charAt(start) == '\t')) start++;
        while (end > start && (value.charAt(end - 1) == ' ' || value.charAt(end - 1) == '\t')) end--;
        return value.substring(start, end);
    }

    private static boolean validName(final String name) {
        if (name.isEmpty()) return false;
        for (int i = 0; i < name.length(); i++) {
            final char c = name.charAt(i);
            if (c <= 0x20 || c >= 0x7f || "()<>@,;:\\\"/[]?={}".indexOf(c) >= 0) return false;
        }
        return true;
    }

    private static boolean containsCookieAssignment(final List<String> headers) {
        // Used only for feedback after malformed input was stripped, never to
        // salvage/send fragments. Whitespace, empty headers and separators alone
        // are not a blocked credential and must not produce a notice.
        for (final var header : headers) {
            for (final var part : header.split(";", -1)) {
                final var pair = trimWhitespace(part);
                final int equals = pair.indexOf('=');
                if (equals > 0 && validName(pair.substring(0, equals))) return true;
            }
        }
        return false;
    }

    private RedirectCookieUtils() { }
}
