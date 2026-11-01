package crypto.crab.app.purl.utils;

import android.app.Activity;
import android.content.Context;

import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;


/**
 * Util class for UI components
 */
public final class ViewUtils {

    public static String URL_TO_PROCESS = "crypto.crab.app.purl.URL_TO_PROCESS";
    /** Text the user typed or pasted on the home screen. Seeds the editor as manual (internal) entry, never as an external share. */
    public static final String URL_TYPED_ENTRY = "crypto.crab.app.purl.URL_TYPED_ENTRY";

    /**
     * Note: redundant, kept from unfinished changes just in case I would try to finish one day.
     *
     * @param context
     * @param colorId
     * @return color based on colorID
     */
    public static int getColor(final Context context, final int colorId) {
        return ContextCompat.getColor(context, colorId);
    }

    /**
     * Defensive context getter (Context can get cleaned up on async calls, e.g. moved to other
     * activity, while still receiving response and try to render it)
     *
     * @param context
     * @return true if context is still active and safe to use
     */
    public static boolean isSafeContext(final Context context) {
        if (context == null) {
            return false;
        }
        else if (context instanceof FragmentActivity) {
            return !((FragmentActivity) (context)).isDestroyed();
        }
        else if (context instanceof Activity) {
            return !((Activity) (context)).isDestroyed();
        }
        return true;
    }

    private ViewUtils() {
        // private
    }

}
