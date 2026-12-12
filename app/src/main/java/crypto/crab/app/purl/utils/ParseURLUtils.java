package crypto.crab.app.purl.utils;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import crypto.crab.app.purl.enums.FastCleanEnum;
import crypto.crab.app.purl.url.Parameter;
import crypto.crab.app.purl.url.UrlWithParams;

/** Local, raw URL component parsing and selection-aware rebuilding. */
public final class ParseURLUtils {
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
        // Preserve the existing raw occurrence when there is no nonempty alternative.
        Parameter primary = null;
        for (final var parameter : parameters) {
            if (parameter.inFragment || !rule.keptParameter.equals(parameter.key)) continue;
            if (primary == null) primary = parameter;
            if (parameter.value != null && !parameter.value.isEmpty()) {
                primary = parameter;
                break;
            }
        }
        if (primary != null) primary.shouldBeAdded = true;

        if (rule == FastCleanEnum.GOOGLE) {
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
