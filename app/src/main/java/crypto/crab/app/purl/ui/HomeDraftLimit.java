package crypto.crab.app.purl.ui;

import android.content.Context;
import android.text.InputFilter;
import android.widget.Toast;

import java.util.Locale;

import crypto.crab.app.purl.R;

/** Keep a Home draft within the same saved-state and intent bound in Home and Visit. */
final class HomeDraftLimit {
    static final int MAX_UNITS = 65_536;

    private HomeDraftLimit() { }

    static InputFilter refuseOverlongEdits(Context context) {
        return (source, start, end, dest, dstart, dend) -> {
            if (dest.length() - (dend - dstart) + (end - start) <= MAX_UNITS) return null;
            showRefusal(context);
            return dest.subSequence(dstart, dend);
        };
    }

    static void showRefusal(Context context) {
        final var limit = String.format(Locale.getDefault(), "%,d", MAX_UNITS);
        Toast.makeText(context, context.getString(R.string.home_too_long, limit), Toast.LENGTH_LONG).show();
    }
}
