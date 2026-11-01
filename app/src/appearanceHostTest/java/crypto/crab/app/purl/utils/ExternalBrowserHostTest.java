package crypto.crab.app.purl.utils;

import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ActivityNotFoundException;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.ResolveInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.ui.PurlActivity;
import crypto.crab.app.purl.ui.preprocess.OpenLinkActivity;
import crypto.crab.app.purl.ui.web.ExplicitVisitActivity;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.i2p.I2pVisitActivity;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** Synthetic local resolver and recorded-Intent checks, not real browser-role/network proof. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
public final class ExternalBrowserHostTest {
    private static final String OWN = "crypto.crab.app.purl";
    private static final Uri URL = Uri.parse("https://example.org/path?v=kept&flag#section%20one");
    private final Application context = ApplicationProvider.getApplicationContext();
    @Test
    public void ownPackageAndAliasesCannotBeExternalTargetsEvenWhenDefault() {
        final var own = browser(OWN, "Entry");
        final var alias = browser(OWN, "Alias");
        assertNull(select(List.of(own, alias), own));
        final var external = browser("org.example.browser", "Main");
        assertTarget(select(List.of(own, alias, external), own), "org.example.browser", "Main");
    }

    @Test
    public void preferredExternalBrowserIsPreserved() {
        final var first = browser("org.example.first", "Main");
        final var preferred = browser("org.example.preferred", "Main");
        assertTarget(select(List.of(first, preferred), preferred), "org.example.preferred", "Main");
    }

    @Test
    public void disabledPrivateAndSiteOnlyHandlersAreNotBrowserChoices() {
        final var disabledActivity = browser("org.example.disabled", "Main");
        disabledActivity.activityInfo.enabled = false;
        final var disabledApp = browser("org.example.disabledapp", "Main");
        disabledApp.activityInfo.applicationInfo.enabled = false;
        final var privateActivity = browser("org.example.private", "Main");
        privateActivity.activityInfo.exported = false;
        final var site = browser("org.example.site", "Main");
        site.filter.addDataAuthority("only.example.org", null);
        final var missingActivity = new ResolveInfo();
        assertNull(select(List.of(disabledActivity, disabledApp, privateActivity, site,
                missingActivity), site));
    }

    @Test
    public void chooserIncludesEveryExplicitExternalTargetBeyondInitialIntentLimit() {
        final var browsers = List.of(browser(OWN, "Entry"),
                browser("org.example.one", "Main"), browser("org.example.two", "Main"),
                browser("org.example.three", "Main"), browser("org.example.four", "Main"));
        final var chooser = select(browsers, browsers.get(0));
        assertEquals(Intent.ACTION_CHOOSER, chooser.getAction());
        assertNull(chooser.getParcelableArrayExtra(Intent.EXTRA_INITIAL_INTENTS));
        assertTrue((chooser.getFlags() & Intent.FLAG_ACTIVITY_NEW_TASK) != 0);
        final Intent primary = chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        assertTarget(primary, "org.example.one", "Main");
        final var alternatives = chooser.getParcelableArrayExtra(Intent.EXTRA_ALTERNATE_INTENTS);
        assertNotNull(alternatives);
        assertEquals(3, alternatives.length);
        for (int index = 0; index < alternatives.length; index++) {
            assertTarget((Intent) alternatives[index],
                    browsers.get(index + 2).activityInfo.packageName, "Main");
        }
    }

    @Test
    public void duplicateResolverRowsDoNotCreateAChooserAndEmptyDiscoveryReturnsNull() {
        final var browser = browser("org.example.browser", "Main");
        assertTarget(select(List.of(browser, browser), null), "org.example.browser", "Main");
        assertNull(select(List.of(), null));
    }

    @Test
    public void httpUriIsPreservedWithoutHttpsUpgradeOrReencoding() {
        final var uri = Uri.parse("http://example.org/a%2Fb?q=one+two&flag#part");
        final var intent = ExternalBrowserUtils.createIntent(OWN, uri,
                List.of(browser("org.example.browser", "Main")), null);
        assertEquals(uri.toString(), intent.getDataString());
        assertEquals(Intent.ACTION_VIEW, intent.getAction());
        assertEquals("org.example.browser", intent.getComponent().getPackageName());
    }

    @Test public void incomingUrlsForwardExactlyToEditorWithoutAnotherEntry() {
        for (String exact : new String[]{"http://example.invalid/a%2Fb?x=1&x=2#p%20q", URL.toString()}) {
            final var owner = Robolectric.buildActivity(OpenLinkActivity.class,
                    new Intent(Intent.ACTION_VIEW, Uri.parse(exact))).create();
            try {
                final var router = owner.get();
                final var outgoing = shadowOf(router).getNextStartedActivity();
                assertNotNull(outgoing);
                assertEquals(new ComponentName(context, PurlActivity.class), outgoing.getComponent());
                assertEquals(exact, outgoing.getStringExtra(ViewUtils.URL_TO_PROCESS));
                assertTrue(router.isFinishing());
                assertNull(shadowOf(router).getNextStartedActivity());
            } finally { owner.destroy(); }
        }
    }

    @Test public void noBrowserAndTorPathsPinSuppliedRouteAgainstOppositeSavedDefault() {
        assertNull("Controlled host fixture", ExternalBrowserUtils.createIntent(context, URL));
        final boolean original = SharedPreferencesUtils.isAppUseTor(context);
        try {
            for (boolean selected : new boolean[]{false, true}) {
                assertTrue(SharedPreferencesUtils.setAppUseTor(context, !selected));
                final var launches = new ArrayList<Intent>();
                RequestUtils.websiteVisitRequest(recording(launches), URL.toString(), selected);
                assertEquals(1, launches.size());
                fixed(launches.get(0), selected);
                assertEquals(!selected, SharedPreferencesUtils.isAppUseTor(context));
            }
        } finally { assertTrue(SharedPreferencesUtils.setAppUseTor(context, original)); }
    }

    @Test public void specialAndInvalidDestinationsCannotFallThroughToExternalTargets() {
        final var launches = new ArrayList<Intent>();
        final var target = recording(launches);
        final String onion = "https://pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion/";
        RequestUtils.websiteVisitRequest(target, onion, false);
        RequestUtils.websiteVisitRequest(target, "http://example.i2p/", false);
        RequestUtils.websiteVisitRequest(target, "file:///synthetic", false);
        assertEquals(2, launches.size());
        assertEquals(new ComponentName(context, WebActivity.class), launches.get(0).getComponent());
        assertEquals(onion, launches.get(0).getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
        assertEquals(new ComponentName(context, I2pVisitActivity.class), launches.get(1).getComponent());
        assertFalse(launches.get(0).hasExtra(ExplicitVisitActivity.WITH_TOR));
        assertFalse(launches.get(1).hasExtra(ExplicitVisitActivity.WITH_TOR));
    }

    @Test public void explicitExternalDispatchAndLaunchFailureNeverImplicitlyRetry() {
        final var query = new Intent(Intent.ACTION_VIEW, URL).addCategory(Intent.CATEGORY_BROWSABLE);
        shadowOf(context.getPackageManager()).addResolveInfoForIntent(query, browser("org.example.browser", "Main"));
        final var candidate = ExternalBrowserUtils.createIntent(context, URL);
        assertNotNull("Synthetic browser fixture must resolve", candidate);
        assertTarget(candidate, "org.example.browser", "Main");
        final var success = new ArrayList<Intent>();
        RequestUtils.websiteVisitRequest(recording(success), URL.toString(), false);
        assertEquals(1, success.size());
        assertTarget(success.get(0), "org.example.browser", "Main");
        final var failure = new ArrayList<Intent>();
        final ContextWrapper removed = new ContextWrapper(context) {
            @Override public void startActivity(Intent intent) {
                failure.add(new Intent(intent));
                if (failure.size() == 1) throw new ActivityNotFoundException("synthetic removal");
            }
        };
        RequestUtils.websiteVisitRequest(removed, URL.toString(), false);
        assertEquals(2, failure.size());
        assertTarget(failure.get(0), "org.example.browser", "Main");
        fixed(failure.get(1), false);
    }

    private Context recording(List<Intent> launches) {
        return new ContextWrapper(context) {
            @Override public void startActivity(Intent intent) { launches.add(new Intent(intent)); }
        };
    }

    private void fixed(Intent intent, boolean tor) {
        assertEquals(new ComponentName(context, ExplicitVisitActivity.class), intent.getComponent());
        assertEquals(URL.toString(), intent.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
        assertTrue(intent.hasExtra(ExplicitVisitActivity.WITH_TOR));
        assertEquals(tor, intent.getBooleanExtra(ExplicitVisitActivity.WITH_TOR, !tor));
    }

    @Test public void deniedPermissionHandlersCannotCreateSoleTargetOrEmptyChooser() {
        final var one = protectedBrowser("org.example.denied.one");
        final var two = protectedBrowser("org.example.denied.two");
        assertNull(discover(List.of(one), one, Set.of()));
        assertNull(discover(List.of(one, two), one, Set.of()));
    }

    @Test public void deniedPreferredHandlerLeavesTheAccessibleBrowserAsSoleTarget() {
        final var denied = protectedBrowser("org.example.denied");
        final var usable = browser("org.example.usable", "Main");
        assertTarget(discover(List.of(denied, usable), denied, Set.of()), "org.example.usable", "Main");
    }

    @Test public void grantedPermissionHandlerRetainsPreferredBrowserSelection() {
        final var granted = protectedBrowser("org.example.granted");
        final var usable = browser("org.example.usable", "Main");
        assertTarget(discover(List.of(usable, granted), granted, Set.of(granted.activityInfo.permission)),
                "org.example.granted", "Main");
    }

    @Test public void sameUidHandlerRetainsPlatformPermissionAllowance() {
        final var shared = protectedBrowser("org.example.shared");
        shared.activityInfo.applicationInfo.uid = android.os.Process.myUid();
        assertTarget(discover(List.of(shared), shared, Set.of()), "org.example.shared", "Main");
    }

    private Intent discover(List<ResolveInfo> candidates, ResolveInfo preferred, Set<String> granted) {
        final var query = new Intent(Intent.ACTION_VIEW, URL).addCategory(Intent.CATEGORY_BROWSABLE);
        final var manager = context.getPackageManager();
        shadowOf(manager).setResolveInfosForIntent(query, candidates);
        final var components = candidates.stream().map(r -> new ComponentName(r.activityInfo.packageName,
                r.activityInfo.name)).toArray(ComponentName[]::new);
        final var selected = new ComponentName(preferred.activityInfo.packageName, preferred.activityInfo.name);
        manager.addPreferredActivity(preferred.filter, IntentFilter.MATCH_CATEGORY_SCHEME, components, selected);
        assertEquals("Fixture really sets the preferred resolver", selected,
                new ComponentName(manager.resolveActivity(query, PackageManager.MATCH_DEFAULT_ONLY).activityInfo.packageName,
                        manager.resolveActivity(query, PackageManager.MATCH_DEFAULT_ONLY).activityInfo.name));
        return ExternalBrowserUtils.createIntent(new ContextWrapper(context) {
            @Override public int checkSelfPermission(String permission) {
                return granted.contains(permission) ? PackageManager.PERMISSION_GRANTED : PackageManager.PERMISSION_DENIED;
            }
        }, URL);
    }

    private static ResolveInfo protectedBrowser(String packageName) {
        final var result = browser(packageName, "Main");
        result.activityInfo.permission = "org.example.browser.PRIVATE";
        result.activityInfo.applicationInfo.uid = android.os.Process.myUid() + 1;
        return result;
    }

    private static Intent select(List<ResolveInfo> candidates, ResolveInfo preferred) {
        return ExternalBrowserUtils.createIntent(OWN, URL, candidates, preferred);
    }

    private static ResolveInfo browser(String packageName, String className) {
        final var result = new ResolveInfo();
        result.filter = new IntentFilter(Intent.ACTION_VIEW);
        result.filter.addCategory(Intent.CATEGORY_BROWSABLE);
        result.filter.addCategory(Intent.CATEGORY_DEFAULT);
        result.filter.addDataScheme("http");
        result.filter.addDataScheme("https");
        result.isDefault = true;
        result.activityInfo = new ActivityInfo();
        result.activityInfo.packageName = packageName;
        result.activityInfo.name = className;
        result.activityInfo.exported = true;
        result.activityInfo.enabled = true;
        result.activityInfo.applicationInfo = new ApplicationInfo();
        result.activityInfo.applicationInfo.enabled = true;
        return result;
    }

    private static void assertTarget(Intent intent, String packageName, String className) {
        assertNotNull(intent);
        assertEquals(Intent.ACTION_VIEW, intent.getAction());
        assertEquals(new ComponentName(packageName, className), intent.getComponent());
        assertFalse(OWN.equals(intent.getComponent().getPackageName()));
        assertTrue(intent.hasCategory(Intent.CATEGORY_BROWSABLE));
        assertEquals(URL.toString(), intent.getDataString());
        assertTrue((intent.getFlags() & Intent.FLAG_ACTIVITY_NEW_TASK) != 0);
        assertTrue(intent.hasExtra("android.support.customtabs.extra.SESSION"));
    }

}
