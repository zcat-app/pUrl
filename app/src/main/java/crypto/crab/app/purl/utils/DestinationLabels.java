package crypto.crab.app.purl.utils;

import android.content.Context;
import crypto.crab.app.purl.R;

/** Local presentation of the existing parsed destination. A label grants no route authority. */
public final class DestinationLabels {
    public static String destination(final Context context, final String url) {
        return context.getString(label(ViewerDestination.classifyUrl(url).kind()));
    }

    public static String savedSource(final Context context, final ViewerDestination.Kind kind) {
        return kind == ViewerDestination.Kind.INVALID ? context.getString(R.string.destination_source_unknown)
                : context.getString(R.string.destination_source_declared, context.getString(label(kind)));
    }

    private static int label(final ViewerDestination.Kind kind) {
        return switch (kind) {
            case ORDINARY -> R.string.destination_web;
            case ONION -> R.string.destination_onion;
            case UNSUPPORTED_I2P -> R.string.destination_eepsite;
            case INVALID -> R.string.destination_unknown;
        };
    }

    private DestinationLabels() { }
}
