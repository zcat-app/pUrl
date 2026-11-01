package crypto.crab.app.purl.utils;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/** Local browser discovery. Every outgoing target is explicit and outside this app. */
public final class ExternalBrowserUtils {

    @Nullable
    public static Intent createIntent(final Context context, final Uri url) {
        final var query = new Intent(Intent.ACTION_VIEW, url)
                .addCategory(Intent.CATEGORY_BROWSABLE);
        final var manager = context.getPackageManager();
        final var accessible = new ArrayList<ResolveInfo>();
        for (final var candidate : manager.queryIntentActivities(query,
                PackageManager.MATCH_ALL | PackageManager.MATCH_DEFAULT_ONLY | PackageManager.GET_RESOLVED_FILTER)) {
            final var activity = candidate.activityInfo;
            // Discovery is not authorization. The system chooser otherwise removes denied targets
            // after launch, hiding the fact that no usable browser exists from our fallback owner.
            if (activity != null && (activity.permission == null
                    || (activity.applicationInfo != null
                        && activity.applicationInfo.uid == android.os.Process.myUid())
                    || context.checkSelfPermission(activity.permission) == PackageManager.PERMISSION_GRANTED)) {
                accessible.add(candidate);
            }
        }
        return createIntent(context.getPackageName(), url, accessible,
                manager.resolveActivity(query, PackageManager.MATCH_DEFAULT_ONLY));
    }

    /** Selection is separate from discovery so synthetic resolver cases need no installed apps. */
    @Nullable
    static Intent createIntent(final String ownPackage, final Uri url,
                               final List<ResolveInfo> candidates, final ResolveInfo preferred) {
        final var targets = new LinkedHashMap<ComponentName, Intent>();
        for (final var candidate : candidates) {
            final var activity = candidate.activityInfo;
            if (!isBrowserFilter(candidate.filter) || activity == null || !activity.exported
                    || !activity.enabled || activity.applicationInfo == null
                    || !activity.applicationInfo.enabled || activity.packageName == null
                    || activity.name == null || ownPackage.equals(activity.packageName)) {
                continue;
            }
            final var component = new ComponentName(activity.packageName, activity.name);
            final var intent = CustomTabsUtils.createIntent().intent
                    .setData(url)
                    .addCategory(Intent.CATEGORY_BROWSABLE)
                    .setComponent(component);
            targets.putIfAbsent(component, intent);
        }
        if (targets.isEmpty()) return null;
        if (preferred != null && preferred.activityInfo != null) {
            final var activity = preferred.activityInfo;
            if (activity.packageName != null && activity.name != null) {
                final var intent = targets.get(new ComponentName(activity.packageName, activity.name));
                if (intent != null) return intent;
            }
        }
        final var intents = targets.values().toArray(new Intent[0]);
        if (intents.length == 1) return intents[0];

        // No implicit VIEW intent, including the primary target: pURL cannot be reselected.
        // ALTERNATE_INTENTS avoids INITIAL_INTENTS' two-additional-activity limit on Android10+.
        final var chooser = Intent.createChooser(intents[0], null);
        final var alternatives = new Intent[intents.length - 1];
        System.arraycopy(intents, 1, alternatives, 0, alternatives.length);
        chooser.putExtra(Intent.EXTRA_ALTERNATE_INTENTS, alternatives);
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return chooser;
    }

    /** Public-SDK equivalent of IntentFilter's browser classification; never reflect hidden ResolveInfo fields. */
    private static boolean isBrowserFilter(@Nullable IntentFilter filter) {
        if (filter == null) return false;
        return filter.hasCategory(Intent.CATEGORY_APP_BROWSER)
                || (filter.hasAction(Intent.ACTION_VIEW) && filter.hasCategory(Intent.CATEGORY_BROWSABLE)
                    && (filter.hasDataScheme("http") || filter.hasDataScheme("https"))
                    && filter.countDataAuthorities() == 0);
    }

    private ExternalBrowserUtils() { }
}
