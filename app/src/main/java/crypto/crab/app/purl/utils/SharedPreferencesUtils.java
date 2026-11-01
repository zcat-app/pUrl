package crypto.crab.app.purl.utils;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.io.IOException;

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

    // Atomic durable authority, as for screen protection: a failed SharedPreferences
    // commit may already change its memory cache. Never publish a rejected choice.
    private static final Object APPEARANCE_LOCK = new Object();
    private static Appearance appearance;
    public static Appearance getAppearance(final Context context) {
        synchronized (APPEARANCE_LOCK) {
            if (appearance == null) {
                try { appearance = AppearanceStore.read(appearanceFile(context)); }
                catch (IOException | RuntimeException failed) { appearance = Appearance.defaults(); }
            }
            return appearance;
        }
    }
    public static boolean updateAppearance(final Context context,
                                           final java.util.function.UnaryOperator<Appearance> change) {
        synchronized (APPEARANCE_LOCK) {
            final var selected = change.apply(getAppearance(context));
            if (!AppearanceStore.write(appearanceFile(context), selected)) return false;
            appearance = selected;
            return true;
        }
    }
    private static File appearanceFile(Context context) {
        return new File(context.getApplicationContext().getFilesDir(), "appearance-v1");
    }
    public static boolean setAppLanguage(final Context context, final String language) {
        SharedPreferences.Editor editor = getSharedPreferences(context).edit();
        editor.putString(APP_LANGUAGE, language);
        return editor.commit();
    }

    public static String getAppLanguage(final Context context) {
        SharedPreferences pref = getSharedPreferences(context);
        return pref.getString(APP_LANGUAGE, null);
    }

    // This setting has its own atomic durable authority: failed SharedPreferences commits
    // may already have changed memory. Keep all access through this utility.
    static final String APP_PROTECT_SCREEN_CONTENT = "screen-capture-v1";
    private static final Object SCREEN_CAPTURE_LOCK = new Object();
    private static volatile boolean screenCaptureLoaded;
    private static volatile boolean screenCaptureEnabled = true;
    private static volatile boolean screenCaptureReadFailed;
    private static File screenCaptureFile;

    public static boolean isAppProtectScreenContent(final Context context) {
        if (!screenCaptureLoaded) loadScreenCapture(context);
        return screenCaptureEnabled;
    }

    public static boolean didScreenCaptureLoadFail(final Context context) {
        if (!screenCaptureLoaded) loadScreenCapture(context);
        return screenCaptureReadFailed;
    }

    private static void loadScreenCapture(final Context context) {
        synchronized (SCREEN_CAPTURE_LOCK) {
            if (screenCaptureLoaded) return;
            screenCaptureFile = new File(context.getApplicationContext().getFilesDir(), APP_PROTECT_SCREEN_CONTENT);
            try { screenCaptureEnabled = ScreenCaptureStore.read(screenCaptureFile); }
            catch (IOException | RuntimeException unreadable) {
                screenCaptureEnabled = true; screenCaptureReadFailed = true;
            }
            screenCaptureLoaded = true;
        }
    }

    public static boolean setAppProtectScreenContent(final Context context, final boolean enabled) {
        boolean accepted;
        synchronized (SCREEN_CAPTURE_LOCK) {
            if (!screenCaptureLoaded) loadScreenCapture(context);
            accepted = ScreenCaptureStore.write(screenCaptureFile, enabled);
            if (accepted) { screenCaptureEnabled = enabled; screenCaptureReadFailed = false; }
        }
        if (accepted) ScreenCapturePolicy.settingChanged();
        return accepted;
    }

    // The pair has one atomic authority. Never mirror a rejected candidate into SharedPreferences memory.
    static final String APP_SHARING_SERVERS = "sharing-servers-v1";
    private static final Object SHARING_SERVERS_LOCK = new Object();
    public static SharingServerConfig getSharingServerConfig(final Context context) throws IOException {
        synchronized (SHARING_SERVERS_LOCK) { return SharingServerStore.read(sharingServerFile(context)); }
    }
    public static boolean setSharingServerConfig(final Context context, final SharingServerConfig config) {
        synchronized (SHARING_SERVERS_LOCK) { return SharingServerStore.write(sharingServerFile(context), config); }
    }
    private static File sharingServerFile(final Context context) {
        return new File(context.getApplicationContext().getFilesDir(), APP_SHARING_SERVERS);
    }

    private SharedPreferencesUtils() {
        // private
    }

}
