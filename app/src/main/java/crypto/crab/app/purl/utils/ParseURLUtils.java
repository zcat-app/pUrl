package crypto.crab.app.purl.utils;

import java.util.ArrayList;
import java.util.regex.Pattern;

import crypto.crab.app.purl.enums.FastCleanEnum;
import crypto.crab.app.purl.url.Parameter;
import crypto.crab.app.purl.url.UrlWithParams;

/**
 * Util class used to process and divide address and query string params.
 */
public final class ParseURLUtils {
    private static final String PARAMETER_REGEX= "([^&=]+)(=([^&]*))?";
    private static final Pattern PARAMETER_PATTERN = Pattern.compile(PARAMETER_REGEX);

    /**
     * Divides URL to address part and to query string part stored in {@link UrlWithParams}
     *
     * @param url
     * @return {@link UrlWithParams}
     */
    public static UrlWithParams parseURLWithParams(final String url) {
        final var parameterIndex = findIndexOfStartOfParameters(url);
        final var parameterList = new ArrayList<Parameter>();

        if (parameterIndex < 1) {
            return new UrlWithParams(url, parameterList);
        }

        final var baseUrl = url.substring(0, parameterIndex);
        final var paramString = url.substring(parameterIndex+ 1);

        final var paramMatcher = PARAMETER_PATTERN.matcher(paramString);
        while (paramMatcher.find()) {
            final var key = paramMatcher.group(1); //extract key
            final var value = paramMatcher.group(3); //extract value

            parameterList.add(new Parameter(key, value));
        }

        return enableParametersFromKnownURLs(new UrlWithParams(baseUrl, parameterList));
    }

    /**
     * Finds index of the first character where query string starts (~ first occurrence of the '?',
     * or in some cases even '#').
     *
     * @param url
     * @return
     */
    private static int findIndexOfStartOfParameters(final String url) {
        final var questionMarkIndex = url.indexOf('?');
        if (questionMarkIndex > -1) {
            return questionMarkIndex;
        }

        // some fucked up websites use fragment symbol # for query string
        // use this workaround to find if it is query string (with any key=value elements),
        // or if it is just fragment
        if (url.contains("=")) {
            final var substringBeforeParameter = url.substring(0, url.indexOf("="));
            final var hashtagBeforeParameter = substringBeforeParameter.indexOf('#');
            return hashtagBeforeParameter;
        }

        return -1;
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
