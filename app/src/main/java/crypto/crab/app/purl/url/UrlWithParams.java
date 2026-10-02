package crypto.crab.app.purl.url;

import java.util.List;

/** Parsed URL components. Selection belongs to each ordered parameter occurrence. */
public class UrlWithParams {
    public final String baseUrl;
    // Uninterpreted fragment including '#', or empty when absent/parsed as parameters.
    public final String fragmentSuffix;
    public final List<Parameter> parameters;

    public UrlWithParams(String baseUrl, String fragmentSuffix, List<Parameter> parameters) {
        this.baseUrl = baseUrl;
        this.fragmentSuffix = fragmentSuffix;
        this.parameters = parameters;
    }
}
