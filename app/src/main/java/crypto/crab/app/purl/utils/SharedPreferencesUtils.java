package crypto.crab.app.purl.utils;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Shared preferences util class used as access layer to Shared preferences of the pURL app.
 * Kinda DAO template.
 */
public final class SharedPreferencesUtils {

    private static final String SHARED_PREF_NAME = "crypto.crab.app.purl";
    public static SharedPreferences getSharedPreferences(Context context) {
        return context.getSharedPreferences(SHARED_PREF_NAME, Context.MODE_PRIVATE);
    }

    private static final String APP_USE_TOR= "APP_USE_TOR";
    public static boolean setAppUseTor(final Context context, final boolean useTor) {
        SharedPreferences.Editor editor = getSharedPreferences(context).edit();
        editor.putBoolean(APP_USE_TOR, useTor);
        return editor.commit();
    }

    public static boolean isAppUseTor(final Context context) {
        SharedPreferences pref = getSharedPreferences(context);
        return pref.getBoolean(APP_USE_TOR, false);
    }

    private static final String APP_USE_JS = "APP_USE_JS";
    public static boolean setAppUseJavascript(final Context context, final boolean useJs) {
        SharedPreferences.Editor editor = getSharedPreferences(context).edit();
        editor.putBoolean(APP_USE_JS, useJs);
        return editor.commit();
    }

    public static boolean isAppUseJavascript(final Context context) {
        SharedPreferences pref = getSharedPreferences(context);
        return pref.getBoolean(APP_USE_JS, true);
    }

    private static final String APP_USE_SAFE_BROWSING = "APP_USE_SAFE_BROWSING";
    public static boolean setAppUseSafeBrowsing(final Context context, final boolean useSafeBrowsing) {
        SharedPreferences.Editor editor = getSharedPreferences(context).edit();
        editor.putBoolean(APP_USE_SAFE_BROWSING, useSafeBrowsing);
        return editor.commit();
    }

    public static boolean isAppUseSafeBrowsing(final Context context) {
        SharedPreferences pref = getSharedPreferences(context);
        return pref.getBoolean(APP_USE_SAFE_BROWSING, true);
    }

    private static final String APP_LANGUAGE = "APP_LANGUAGE";
    public static boolean setAppLanguage(final Context context, final String language) {
        SharedPreferences.Editor editor = getSharedPreferences(context).edit();
        editor.putString(APP_LANGUAGE, language);
        return editor.commit();
    }

    public static String getAppLanguage(final Context context) {
        SharedPreferences pref = getSharedPreferences(context);
        return pref.getString(APP_LANGUAGE, null);
    }

    private SharedPreferencesUtils() {
        // private
    }

}
