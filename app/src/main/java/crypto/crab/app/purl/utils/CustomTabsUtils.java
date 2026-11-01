package crypto.crab.app.purl.utils;

import static android.content.Intent.FLAG_ACTIVITY_NEW_TASK;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;

import androidx.browser.customtabs.CustomTabsClient;
import androidx.browser.customtabs.CustomTabsIntent;

/**
 * Chrome custom tabs util class to initialize custom tabs in case the user do not want to rely on
 * Tor rerouting and want to use clearnet for links in the pURL.
 */
public final class CustomTabsUtils {

    public static void initChromeTabs(final Context context) {
        final var browserIntent = new Intent("android.intent.action.VIEW", Uri.parse("http://"));
        final var resolveInfo = context.getPackageManager().resolveActivity(browserIntent, PackageManager.MATCH_DEFAULT_ONLY);
        if (resolveInfo != null) {
            final var packageName = resolveInfo.activityInfo.packageName;

            if (packageName != null && !packageName.isEmpty()
                    && !packageName.equals(context.getPackageName())) {
                CustomTabsClient.connectAndInitialize(context, packageName);
            }
        }
    }

    public static CustomTabsIntent createIntent() {
        final var customTabIntentBuilder = new CustomTabsIntent.Builder();
        customTabIntentBuilder.setToolbarColor(Color.BLACK);
        customTabIntentBuilder.setSecondaryToolbarColor(Color.BLACK);
        final var customTabsIntent = customTabIntentBuilder.build();
        customTabsIntent.intent.setFlags(FLAG_ACTIVITY_NEW_TASK);
        return customTabsIntent;
    }

    private CustomTabsUtils() {
        // private
    }
}
