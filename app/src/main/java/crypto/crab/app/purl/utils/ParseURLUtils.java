package crypto.crab.app.purl.utils;

import java.util.ArrayList;
import java.util.List;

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

    // Get URL with allowed 'white-listed' query strings (usually necessary to load the correct content)
    private static UrlWithParams enableParametersFromKnownURLs(final UrlWithParams urlWithParams) {
        final var baseUrl = urlWithParams.baseUrl;
        final var parameterList = urlWithParams.parameters;

        //over all white listed URL
        for (final var fastCleanEnum : FastCleanEnum.values()) {
            if (baseUrl.contains(fastCleanEnum.base)) {
                //over all query string
                for (final Parameter parameter : parameterList) {
                    //if whitelisted, keep
                    if (fastCleanEnum.keptParameter.equals(parameter.key)) {
                        parameter.shouldBeAdded = true;
                        break;
                    }
                }
                break;
            }
        }
        return urlWithParams;
    }


    private ParseURLUtils() {
        // private
    }
}
