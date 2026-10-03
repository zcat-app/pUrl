package crypto.crab.app.purl.utils;

/** Compatibility at the OkHttp-to-WebResourceResponse boundary. */
public final class WebResponseUtils {
    /** HTTP/2 omits this metadata, but Android requires a nonblank ASCII phrase. */
    public static String reasonPhrase(final String phrase) {
        if (phrase == null || phrase.trim().isEmpty()) return "HTTP response";
        for (int i = 0; i < phrase.length(); i++) {
            if (phrase.charAt(i) > 0x7f) return "HTTP response";
        }
        return phrase;
    }

    private WebResponseUtils() { }
}
