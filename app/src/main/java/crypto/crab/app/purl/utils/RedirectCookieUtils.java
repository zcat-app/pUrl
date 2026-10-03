package crypto.crab.app.purl.utils;

import android.webkit.CookieManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;

/** Removes redirected credentials; never adds values absent from the original viewer request. */
public final class RedirectCookieUtils {
    public static Call createCall(final OkHttpClient selectedClient, final Request original) {
        return createCall(selectedClient, original, () -> { });
    }

    public static Call createCall(final OkHttpClient selectedClient, final Request original,
                                  final Runnable onCookiesBlocked) {
        final var firstExchange = new AtomicBoolean(true);
        // A network interceptor runs for each redirect hop. An application interceptor
        // would see only the initial call. newBuilder shares transport resources and
        // retains the selected proxy; the caller continues to gate the original client.
        return selectedClient.newBuilder().addNetworkInterceptor(chain -> chain.proceed(
                forHop(original, chain.request(), firstExchange.getAndSet(false),
                        url -> CookieManager.getInstance().getCookie(url), onCookiesBlocked)))
                .build().newCall(original);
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
