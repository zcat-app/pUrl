package crypto.crab.app.purl.utils;

import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Pattern;

import crypto.crab.app.purl.enums.FastCleanEnum;
import crypto.crab.app.purl.url.Parameter;
import crypto.crab.app.purl.url.UrlWithParams;

/** Local, raw URL component parsing and selection-aware rebuilding. */
public final class ParseURLUtils {
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z0-9_-]+");
    private static final Pattern TIMESTAMP = Pattern.compile("[0-9]+|(?:[0-9]+h)?(?:[0-9]+m)?(?:[0-9]+s)?");

    public static UrlWithParams parseURLWithParams(final String input) {
        final var url = input == null ? "" : input;
        final var fragmentIndex = url.indexOf('#');
        final var beforeFragment = fragmentIndex < 0 ? url : url.substring(0, fragmentIndex);
        var fragmentSuffix = fragmentIndex < 0 ? "" : url.substring(fragmentIndex);
        final var queryIndex = beforeFragment.indexOf('?');
        final var baseUrl = queryIndex < 0 ? beforeFragment : beforeFragment.substring(0, queryIndex);
        final var parameters = new ArrayList<Parameter>();
        if (queryIndex >= 0) {
            parseParameters(beforeFragment.substring(queryIndex + 1), false, parameters);
        }
        if (!fragmentSuffix.isEmpty()
                && FragmentQueryRules.usesFragmentParameters(baseUrl, fragmentSuffix.substring(1))) {
            parseParameters(fragmentSuffix.substring(1), true, parameters);
            fragmentSuffix = "";
        }
        return enableParametersFromKnownURLs(new UrlWithParams(baseUrl, fragmentSuffix, parameters));
    }

    private static void parseParameters(final String raw, final boolean inFragment,
                                        final List<Parameter> parameters) {
        if (raw.isEmpty()) {
            return;
        }
        // Split only literal delimiters: never decode/re-encode values or reorder occurrences.
        for (final var token : raw.split("&", -1)) {
            final var equalsIndex = token.indexOf('=');
            parameters.add(new Parameter(equalsIndex < 0 ? token : token.substring(0, equalsIndex),
                    equalsIndex < 0 ? null : token.substring(equalsIndex + 1), inFragment));
        }
    }

    public static String rebuildURL(final UrlWithParams parsed) {
        final var result = new StringBuilder(parsed.baseUrl);
        appendSelected(result, parsed.parameters, false);
        result.append(parsed.fragmentSuffix);
        appendSelected(result, parsed.parameters, true);
        return result.toString();
    }

    private static void appendSelected(final StringBuilder result, final List<Parameter> parameters,
                                       final boolean inFragment) {
        var first = true;
        for (final var parameter : parameters) {
            if (!parameter.shouldBeAdded || parameter.inFragment != inFragment) {
                continue;
            }
            result.append(first ? (inFragment ? '#' : '?') : '&');
            result.append(parameter.key);
            if (parameter.value != null) {
                result.append('=').append(parameter.value);
            }
            first = false;
        }
    }

    private static UrlWithParams enableParametersFromKnownURLs(final UrlWithParams urlWithParams) {
        final var rule = FastCleanEnum.forUrl(urlWithParams.baseUrl);
        if (rule == null) return urlWithParams;
        final var parameters = urlWithParams.parameters;
        final boolean youtube = rule == FastCleanEnum.YOUTUBE || rule == FastCleanEnum.YOUTU_BE;
        // A video ID is opaque but must have a value. Preserve legacy empty search defaults.
        Parameter primary = null;
        for (final var parameter : parameters) {
            if (parameter.inFragment || !rule.keptParameter.equals(parameter.key)) continue;
            if (!youtube && primary == null) primary = parameter;
            if (parameter.value != null && !parameter.value.isEmpty()) {
                primary = parameter;
                break;
            }
        }
        if (primary != null) primary.shouldBeAdded = true;

        if (youtube) {
            selectYouTubeExtras(rule, URI.create(urlWithParams.baseUrl).getRawPath(), parameters, primary);
        } else if (rule == FastCleanEnum.GOOGLE) {
            final var path = URI.create(urlWithParams.baseUrl).getRawPath();
            if ("/maps/search".equals(path) || "/maps/search/".equals(path)) {
                final var api = firstValue(parameters, "api", "1"::equals);
                final var query = firstValue(parameters, "query", value -> true);
                if (api != null && query != null) {
                    api.shouldBeAdded = true;
                    query.shouldBeAdded = true;
                }
            }
        }
        return urlWithParams;
    }

    private static void selectYouTubeExtras(final FastCleanEnum rule, final String path,
                                             final List<Parameter> parameters, final Parameter video) {
        final boolean playlist = rule == FastCleanEnum.YOUTUBE && "/playlist".equals(path);
        final boolean watch = rule == FastCleanEnum.YOUTUBE && "/watch".equals(path) && video != null;
        final boolean shortLink = rule == FastCleanEnum.YOUTU_BE && path.startsWith("/")
                && matchesValue(path.substring(1), IDENTIFIER);
        if (!playlist && !watch && !shortLink) return;

        final var list = firstValue(parameters, "list", value -> matchesValue(value, IDENTIFIER));
        if (playlist && list == null) return;
        if (list != null) list.shouldBeAdded = true;
        final var time = firstValue(parameters, "t", value -> matchesValue(value, TIMESTAMP));
        if (time != null) time.shouldBeAdded = true;
    }

    // Decode once for validation only. The original occurrence is always serialized verbatim.
    private static boolean matchesValue(final String raw, final Pattern pattern) {
        if (raw.isEmpty()) return false;
        try {
            return pattern.matcher(URLDecoder.decode(raw, "UTF-8")).matches();
        } catch (IllegalArgumentException malformedEscape) {
            return false;
        } catch (UnsupportedEncodingException impossible) {
            throw new AssertionError(impossible);
        }
    }

    private static Parameter firstValue(final List<Parameter> parameters, final String key,
                                        final Predicate<String> valid) {
        for (final var parameter : parameters) {
            if (!parameter.inFragment && key.equals(parameter.key) && parameter.value != null
                    && !parameter.value.isEmpty() && valid.test(parameter.value)) {
                return parameter;
            }
        }
        return null;
    }

    private ParseURLUtils() {
        // private
    }
}
