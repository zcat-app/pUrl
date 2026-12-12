package crypto.crab.app.purl.ui;

import android.content.Context;
import android.widget.Toast;

import java.util.Locale;

import crypto.crab.app.purl.R;

/** Whole-edit URL admission shared by Home, Visit and Saved. */
final class HomeDraftLimit {
    static final int MAX_UNITS = 65_536;

    private HomeDraftLimit() { }

    static boolean fits(int retained, int inserted) {
        // Allow deletion even while a legacy record still exceeds the interactive limit.
        return inserted == 0 || inserted <= MAX_UNITS - retained;
    }

    static void showRefusal(Context context) {
        final var limit = String.format(Locale.getDefault(), "%,d", MAX_UNITS);
        Toast.makeText(context, context.getString(R.string.home_too_long, limit), Toast.LENGTH_LONG).show();
    }
}
