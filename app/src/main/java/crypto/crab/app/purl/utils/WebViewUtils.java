package crypto.crab.app.purl.utils;

import static crypto.crab.app.purl.utils.TextUtils.EXPORT_DATE_FORMAT;

import java.net.URI;
import java.util.Date;

/**
 * Util class for Web Activity
 */
public final class WebViewUtils {

    public static String getExportFileName(final String url, final String extension) {
        final var dateTimePrint = EXPORT_DATE_FORMAT.format(new Date().getTime());
        return "website-" + exportHost(url) + "-v_" + dateTimePrint + "." + extension;
    }

    private static String exportHost(final String url) {
        if (url == null) return "page";
        try {
            final var uri = URI.create(url);
            final String host = uri.getHost();
            if (("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                    && uri.getPort() <= 65535 && host != null && host.length() <= 128
                    && host.matches("[a-zA-Z0-9.-]+")) {
                return host.replace('.', '_');
            }
        } catch (IllegalArgumentException malformed) {
            // Never use the raw authority as a fallback. It can contain credentials.
        }
        return "page";
    }

    private WebViewUtils() {
        // private
    }
}
