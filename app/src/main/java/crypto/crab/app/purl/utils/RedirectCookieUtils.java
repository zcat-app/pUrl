package crypto.crab.app.purl.utils;

import android.webkit.CookieManager;

import java.io.IOException;
import java.net.ProtocolException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

import okhttp3.Authenticator;
import okhttp3.Call;
import okhttp3.CookieJar;
import okhttp3.Interceptor;
import okhttp3.Cookie;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okhttp3.MediaType;
import okio.BufferedSource;

/** Scopes redirected credentials and referrers, optionally accepting original-site page cookies. */
public final class RedirectCookieUtils {
    /** Manual traversal policy is separate from the executing client's disabled follow-up engine. */
    public enum RedirectPolicy { SELECTED_CLIENT, ADMITTED_HTTP_HTTPS, ADMITTED_NYM_HTTPS }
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

    /** Local destination admission. A refusal must throw before any connection is acquired. */
    @FunctionalInterface
    public interface Admission {
        void check(Request request) throws IOException;
    }

    /** The caller checks its fixed route generation and workload, without replaying either. */
    @FunctionalInterface
    public interface HopGuard {
        void check() throws IOException;
    }

    /**
     * Explicit redirect traversal with pre-connection destination and workload admission.
     * The selected client's proxy, pool, dispatcher and TLS validators are retained.
     * The returned single Call owns cancellation across every hop. Existing overloads
     * deliberately retain their previous behavior until the viewer adopts this path.
     * HTTP 421, 503 with Retry-After numeric zero, and overflowing numeric 503
     * Retry-After values fail with ProtocolException instead of an automatic replay.
     */
    public static Call createCall(final OkHttpClient selectedClient, final Request original,
                                  final boolean topLevel, final Runnable onCookiesBlocked,
                                  final Runnable onIssuedCookieUsed, final Admission admission,
                                  final HopGuard guard) {
        return createCall(selectedClient, original, topLevel, onCookiesBlocked, onIssuedCookieUsed,
                admission, guard, RedirectPolicy.SELECTED_CLIENT);
    }

    public static Call createCall(final OkHttpClient selectedClient, final Request original,
                                  final boolean topLevel, final Runnable onCookiesBlocked,
                                  final Runnable onIssuedCookieUsed, final Admission admission,
                                  final HopGuard guard, final RedirectPolicy policy) {
        return createCall(selectedClient, original, topLevel, onCookiesBlocked, onIssuedCookieUsed,
                admission, guard, new CookieAccess() {
                    @Override public String get(final String url) {
                        return CookieManager.getInstance().getCookie(url);
                    }
                    @Override public boolean store(final String url, final String header,
                                                   final long deadline) throws IOException {
                        return ResponseCookieStore.store(url, header, deadline);
                    }
                }, policy);
    }

    // Package-private injection only for owned wire fixtures; Android's CookieManager
    // does not run in local JVM tests. Production always delegates to the browser store.
    interface CookieAccess {
        String get(String url);
        boolean store(String url, String header, long deadline) throws IOException;
    }

    static Call createCall(final OkHttpClient selectedClient, final Request original,
                           final boolean topLevel, final Runnable onCookiesBlocked,
                           final Runnable onIssuedCookieUsed, final Admission admission,
                           final HopGuard guard, final CookieAccess cookies) {
        return createCall(selectedClient, original, topLevel, onCookiesBlocked, onIssuedCookieUsed,
                admission, guard, cookies, RedirectPolicy.SELECTED_CLIENT);
    }

    static Call createCall(final OkHttpClient selectedClient, final Request original,
                           final boolean topLevel, final Runnable onCookiesBlocked,
                           final Runnable onIssuedCookieUsed, final Admission admission,
                           final HopGuard guard, final CookieAccess cookies, final RedirectPolicy policy) {
        java.util.Objects.requireNonNull(policy);
        java.util.Objects.requireNonNull(admission);
        java.util.Objects.requireNonNull(guard);
        java.util.Objects.requireNonNull(cookies);
        final var client = selectedClient.newBuilder()
                .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
                // Only this adapter's original/accepted cookie authority may be sent.
                .cookieJar(CookieJar.NO_COOKIES)
                .authenticator(Authenticator.NONE).proxyAuthenticator(Authenticator.NONE)
                .addInterceptor(chain -> followAdmittedRedirects(chain, selectedClient, original,
                        topLevel, onCookiesBlocked, onIssuedCookieUsed, admission, guard, cookies, policy))
                .addNetworkInterceptor(chain -> {
                    // An additional guard prevents a generation retired during connection
                    // acquisition from transmitting. Pre-connection admission lives above.
                    checkActive(chain, guard);
                    final var response = chain.proceed(chain.request());
                    // OkHttp 5.5 retries 503 Retry-After:0 and coalesced 421 even when
                    // retryOnConnectionFailure is false. Refuse these follow-up seams
                    // before its retry engine can issue an unadmitted exchange.
                    try {
                        if (response.code() == 421 || response.code() == 503
                                && retryAfterZero(response.header("Retry-After"))) {
                            throw new ProtocolException("Automatic response retry refused");
                        }
                        return response;
                    } catch (IOException | RuntimeException failure) {
                        response.close();
                        throw failure;
                    }
                }).build();
        return client.newCall(original);
    }

    private static Response followAdmittedRedirects(final Interceptor.Chain chain,
                                                    final OkHttpClient selectedClient,
                                                    final Request original, final boolean topLevel,
                                                    final Runnable onBlocked, final Runnable onUsed,
                                                    final Admission admission, final HopGuard guard,
                                                    final CookieAccess cookies, final RedirectPolicy policy) throws IOException {
        final var session = topLevel ? new Session(original) : null;
        final var referrer = new RedirectReferrerPolicy();
        var request = original;
        Response prior = null;
        int followed = 0;
        while (true) {
            final boolean first = followed == 0;
            checkActive(chain, guard);
            request = referrer.apply(session == null
                    ? forHop(original, request, first, cookies::get, onBlocked)
                    : session.forHop(request, first, cookies::get, onBlocked, onUsed), first);
            admission.check(request);
            // Admission can be nontrivial local work; retirement/cancellation during it
            // cannot authorize a connection. The workload owner also cancels this Call.
            checkActive(chain, guard);
            final var response = chain.proceed(request).newBuilder().priorResponse(prior).build();
            boolean retained = false;
            try {
                checkActive(chain, guard);
                referrer.onResponse(response);
                if (session != null && sameOrigin(original.url(), response.request().url())) {
                    final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
                    for (final var header : response.headers("Set-Cookie")) {
                        checkActive(chain, guard);
                        final var cookie = unambiguousCookie(response.request().url(), header);
                        final var pair = responsePair(header);
                        if (cookie != null && pair != null && cookies.store(
                                response.request().url().toString(), header, deadline)) {
                            session.accept(cookie, pair);
                        }
                    }
                    checkActive(chain, guard);
                }
                final var next = redirectRequest(response, selectedClient, policy);
                if (next == null || next.body() != null && next.body().isOneShot()) {
                    retained = true;
                    return response;
                }
                if (++followed > 20) throw new ProtocolException("Too many redirect requests");
                // Response history has metadata only, never a readable live stream.
                prior = response.newBuilder().body(historyBody(response.body())).build();
                request = next;
            } catch (RuntimeException error) {
                final var failure = new ProtocolException("Redirect processing unavailable");
                failure.initCause(error);
                throw failure;
            } finally {
                if (!retained) response.close();
            }
        }
    }

    private static void checkActive(final Interceptor.Chain chain, final HopGuard guard) throws IOException {
        if (chain.call().isCanceled()) throw new IOException("Request cancelled");
        guard.check();
        if (chain.call().isCanceled()) throw new IOException("Request cancelled");
    }

    private static ResponseBody historyBody(final ResponseBody body) {
        final var type = body.contentType();
        final long length = body.contentLength();
        return new ResponseBody() {
            @Override public MediaType contentType() { return type; }
            @Override public long contentLength() { return length; }
            @Override public BufferedSource source() {
                throw new IllegalStateException("Redirect history body unavailable");
            }
            @Override public void close() { }
        };
    }

    private static boolean retryAfterZero(final String value) throws ProtocolException {
        if (value == null || value.isEmpty()) return false;
        // OkHttp recognizes only ASCII digits. Check the same integer bound without
        // allowing its Integer.valueOf overflow to escape as an unchecked crash.
        long number = 0;
        for (int i = 0; i < value.length(); i++) {
            final char c = value.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        for (int i = 0; i < value.length(); i++) {
            number = number * 10 + value.charAt(i) - '0';
            if (number > Integer.MAX_VALUE) throw new ProtocolException("Invalid response retry delay");
        }
        return number == 0;
    }

    /** Pinned OkHttp 5.5 redirect method rules, without its automatic follow-up engine. */
    private static Request redirectRequest(final Response response, final OkHttpClient selectedClient,
                                           final RedirectPolicy policy) throws IOException {
        final int code = response.code();
        if (policy == RedirectPolicy.SELECTED_CLIENT && !selectedClient.followRedirects() || code != 300 && code != 301 && code != 302
                && code != 303 && code != 307 && code != 308) return null;
        final var location = response.header("Location");
        if (location == null) return null;
        final var previous = response.request();
        final var confirmed = policy == RedirectPolicy.ADMITTED_NYM_HTTPS
                ? previous.tag(NymDestinationPolicy.CredentialLink.class) : null;
        // Relative Location values inherit their base authority. Drop the initial
        // link's user information before resolution. Explicit userinfo still fails raw admission.
        final var base = confirmed == null ? previous.url() : HttpUrl.get(confirmed.clean());
        final var target = base.resolve(location);
        if (target == null || policy == RedirectPolicy.SELECTED_CLIENT && !selectedClient.followSslRedirects()
                && !previous.url().scheme().equals(target.scheme())) return null;
        validateRawRedirect(base, location, target, policy);
        final var builder = previous.newBuilder().url(target);
        if (confirmed != null) builder.tag(NymDestinationPolicy.CredentialLink.class, null).removeHeader("Authorization");
        final var method = previous.method();
        if (!method.equals("GET") && !method.equals("HEAD")) {
            final boolean toGet = code == 303 ? !method.equals("PROPFIND")
                    : code != 307 && code != 308 && !method.equals("PROPFIND") && !method.equals("QUERY");
            if (toGet) {
                builder.method("GET", null).removeHeader("Transfer-Encoding")
                        .removeHeader("Content-Length").removeHeader("Content-Type");
            }
        }
        if (!sameOrigin(previous.url(), target)) builder.removeHeader("Authorization");
        return builder.build();
    }

    /** Validate the original spelling, including empty user information erased by HttpUrl. */
    private static void validateRawRedirect(final HttpUrl previous, final String location,
                                            final HttpUrl canonicalTarget,
                                            final RedirectPolicy policy) throws ProtocolException {
        try {
            final var reference = new URI(location);
            // URI treats an empty network-path authority as an absolute path. HttpUrl
            // can treat a later segment as the authority, even if the host matches.
            if (policy == RedirectPolicy.ADMITTED_NYM_HTTPS
                    && location.startsWith("//") && reference.getRawAuthority() == null) {
                throw new ProtocolException("Ambiguous redirect destination refused");
            }
            final var raw = new URI(previous.toString()).resolve(reference).toString();
            final boolean permitted = policy == RedirectPolicy.ADMITTED_NYM_HTTPS
                    ? NymDestinationPolicy.permitsUrl(raw)
                    : ViewerDestination.classifyUrl(raw).kind() != ViewerDestination.Kind.INVALID;
            if (!permitted || !HttpUrl.get(raw).host().equals(canonicalTarget.host())) {
                throw new ProtocolException("Ambiguous redirect destination refused");
            }
            // URI is used only for raw authority/scheme admission. Its query-only
            // resolution changes paths differently from OkHttp; the actual request
            // must retain canonicalTarget and the pinned client's wire semantics.
        } catch (URISyntaxException | IllegalArgumentException invalid) {
            final var failure = new ProtocolException("Ambiguous redirect destination refused");
            failure.initCause(invalid);
            throw failure;
        }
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
