package crypto.crab.app.purl.utils;

import static java.lang.Math.min;
import static crypto.crab.app.purl.utils.TextUtils.EXPORT_DATE_FORMAT;

import java.util.Date;

/**
 * Util class for Web Activity
 */
public final class WebViewUtils {

    public static String getExportFileName(final String url, final String extension) {
        final var startIndex = url.indexOf("//")+2;
        if (startIndex < 0) {
            return createFileName(url)  + "." + extension;
        }

        final var endIndex = getMaxIndex(url, startIndex);
        return createFileName(url.substring(startIndex, endIndex)) + "." + extension;
    }

    private static String createFileName(final String url) {
        final var cleanUrl = url.replaceAll("\\.", "_");
        final var dateTimePrint = EXPORT_DATE_FORMAT.format(new Date().getTime());
        return "website-" + cleanUrl + "-v_" + dateTimePrint;
    }

    private static int getMaxIndex(final String base, final int startIndex) {
        var endDivIndex = base.indexOf("/", startIndex);
        endDivIndex = endDivIndex < startIndex ? base.length() : endDivIndex;
        var endParamIndex = base.indexOf("?", startIndex);
        endParamIndex = endParamIndex < startIndex ? base.length() : endParamIndex;
        var endRefIndex = base.indexOf("#", startIndex);
        endRefIndex = endRefIndex < startIndex ? base.length() : endRefIndex;


        return min(endDivIndex, min(endParamIndex, endRefIndex));
    }

    private WebViewUtils() {
        // private
    }
}
