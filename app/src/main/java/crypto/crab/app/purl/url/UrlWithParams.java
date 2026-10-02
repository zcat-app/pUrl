package crypto.crab.app.purl.url;

import java.util.List;

/**
 * Record like data holder for URL and its query string params
 */
public class UrlWithParams {
    //'base' URL without query string
    public final String baseUrl;
    //collection of query string params
    public final List<Parameter> parameters;

    public UrlWithParams(String baseUrl, List<Parameter> parameters) {
        this.baseUrl = baseUrl;
        this.parameters = parameters;
    }
}
