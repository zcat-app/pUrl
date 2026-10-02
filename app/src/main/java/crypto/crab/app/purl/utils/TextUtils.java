package crypto.crab.app.purl.utils;

import android.content.Context;

import java.text.SimpleDateFormat;
import java.util.Locale;

import crypto.crab.app.purl.R;

/**
 * Util class for text manipulation and formatting.
 */
public final class TextUtils {

    public static final SimpleDateFormat DD_MM_YY_HH_MM_DATE_FORMAT = new SimpleDateFormat("dd.MM.yy HH:mm:ss");
    public static final SimpleDateFormat EXPORT_DATE_FORMAT = new SimpleDateFormat("dd-MM-yyyy_HH-mm-ss");

    public static String getTopic(final Context context, final String topic) {
        if (topic == null) {
            return context.getString(R.string.all);
        }

        if (topic.isBlank()) {
            return context.getString(R.string.no_topic);
        }

        return topic;
    }

    private TextUtils() {
        // private
    }
}
