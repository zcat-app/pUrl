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

    private static BrowsingStore browsing;

    private static synchronized BrowsingStore browsing(Context context) {
        if (browsing == null) {
            final String system = java.util.Locale.getDefault().getLanguage();
            final String fallback = java.util.Set.of("cs", "en", "es", "ru").contains(system) ? system : "en";
            final var file = new File(context.getApplicationContext().getFilesDir(), "browsing-v1");
            browsing = new BrowsingStore(file, () -> {
                final var legacy = getSharedPreferences(context);
                return new BrowsingStore.Choices(legacy.getBoolean("APP_USE_TOR", false),
                        legacy.getBoolean("APP_USE_JS", true), legacy.getBoolean("APP_USE_SAFE_BROWSING", true),
                        legacy.getString("APP_LANGUAGE", fallback));
            }, fallback);
        }
        return browsing;
    }

    public static void initializeBrowsing(Context context) {
        final var store = browsing(context);
        // Migration and subsequent user writes share the same lock. Never re-install a stale snapshot.
        new Thread(() -> store.update(current -> current), "browsing-migrate").start();
    }

    public static boolean didBrowsingLoadFail(Context context) {
        return browsing(context).unreadable();
    }

    public static boolean setAppUseTor(Context context, boolean enabled) {
        return browsing(context).update(c -> new BrowsingStore.Choices(enabled, c.scripts(), c.safe(), c.language()));
    }

    public static boolean isAppUseTor(Context context) {
        return browsing(context).get().tor();
    }

    public static boolean setAppUseJavascript(Context context, boolean enabled) {
        return browsing(context).update(c -> new BrowsingStore.Choices(c.tor(), enabled, c.safe(), c.language()));
    }

    public static boolean isAppUseJavascript(Context context) {
        return browsing(context).get().scripts();
    }

    public static boolean setAppUseSafeBrowsing(Context context, boolean enabled) {
        return browsing(context).update(c -> new BrowsingStore.Choices(c.tor(), c.scripts(), enabled, c.language()));
    }

    public static boolean isAppUseSafeBrowsing(Context context) {
        return browsing(context).get().safe();
    }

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
        return browsing(context).update(c -> new BrowsingStore.Choices(c.tor(), c.scripts(), c.safe(), language));
    }

    public static String getAppLanguage(final Context context) {
        return browsing(context).get().language();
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
