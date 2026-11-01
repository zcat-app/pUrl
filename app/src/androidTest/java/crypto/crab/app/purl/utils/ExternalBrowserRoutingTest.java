package crypto.crab.app.purl.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeNotNull;

import android.app.Instrumentation;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.widget.EditText;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.ui.web.ExplicitVisitActivity;
import crypto.crab.app.purl.i2p.I2pVisitActivity;
import crypto.crab.app.purl.ui.PurlActivity;
import crypto.crab.app.purl.ui.preprocess.OpenLinkActivity;
import crypto.crab.app.purl.ui.web.WebActivity;

/** Prepared for P-056; synthetic intent checks never launch a browser or fetch a URL. */
@RunWith(AndroidJUnit4.class)
public class ExternalBrowserRoutingTest {
    private static final String OWN = "crypto.crab.app.purl";
    private static final Uri URL = Uri.parse("https://example.org/path?v=kept&flag#section%20one");
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();

    @Test
    public void manifestAdvertisesHostlessHttpAndHttpsBrowserHandling() {
        final var entry = new ComponentName(context, OpenLinkActivity.class);
        for (final var scheme : List.of("http", "https")) {
            final var query = new Intent(Intent.ACTION_VIEW, Uri.fromParts(scheme, "", null))
                    .addCategory(Intent.CATEGORY_BROWSABLE);
            final var results = context.getPackageManager().queryIntentActivities(query,
                    PackageManager.MATCH_ALL | PackageManager.MATCH_DEFAULT_ONLY | PackageManager.GET_RESOLVED_FILTER);
            assertTrue("Missing generic " + scheme + " browser handler", results.stream().anyMatch(
                    result -> result.filter != null && result.filter.countDataAuthorities() == 0
                            && result.filter.hasAction(Intent.ACTION_VIEW)
                            && result.filter.hasCategory(Intent.CATEGORY_BROWSABLE)
                            && result.filter.hasDataScheme(scheme) && result.activityInfo != null
                            && entry.equals(new ComponentName(result.activityInfo.packageName,
                            result.activityInfo.name))));
        }
    }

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

    @Test
    public void failedExternalLaunchUsesExplicitViewerInsteadOfImplicitRetry() {
        // Requires at least one installed external browser; no actual browser is launched.
        assumeNotNull(ExternalBrowserUtils.createIntent(context, URL));
        final var launches = new ArrayList<Intent>();
        final var intercept = new ContextWrapper(context) {
            @Override public void startActivity(Intent intent) {
                launches.add(new Intent(intent));
                if (launches.size() == 1) throw new ActivityNotFoundException("synthetic removal");
            }
        };
        RequestUtils.websiteVisitRequest(intercept, URL.toString(), false);
        assertEquals(2, launches.size());
        assertExternal(launches.get(0));
        assertFixedViewer(launches.get(1), false);
        assertEquals(URL.toString(), launches.get(1).getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
    }

    @Test
    public void acceptedExternalDispatchDoesNotAlsoOpenTheViewer() {
        assumeNotNull(ExternalBrowserUtils.createIntent(context, URL));
        final var launches = new ArrayList<Intent>();
        final var intercept = recordingContext(launches);
        RequestUtils.websiteVisitRequest(intercept, URL.toString(), false);
        assertEquals(1, launches.size());
        assertExternal(launches.get(0));
    }

    @Test
    public void torAndI2pVisitsStayInsideTheirExplicitViewerEntries() {
        final var launches = new ArrayList<Intent>();
        final var intercept = recordingContext(launches);
        RequestUtils.websiteVisitRequest(intercept, URL.toString(), true);
        RequestUtils.websiteVisitRequest(intercept, "http://example.i2p/", false);
        assertEquals(2, launches.size());
        assertFixedViewer(launches.get(0), true);
        assertEquals(new ComponentName(context, I2pVisitActivity.class), launches.get(1).getComponent());
    }

    @Test
    public void editorBrowserUsesCurrentOutputInBothSkinsWithoutChangingInAppOpenOrReplaying() {
        final boolean previousTor = SharedPreferencesUtils.isAppUseTor(context);
        final Appearance previousAppearance = SharedPreferencesUtils.getAppearance(context);
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        try {
            assertTrue(SharedPreferencesUtils.setAppUseTor(context, false));
            for (Appearance.Skin skin : Appearance.Skin.values())
                for (Appearance.Mode mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
                    assertTrue(SharedPreferencesUtils.updateAppearance(context, old -> old.select(skin).mode(mode)));
                    final var launches = new ArrayList<Intent>();
                    final var monitor = new Instrumentation.ActivityMonitor() {
                        @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                            launches.add(new Intent(intent));
                            return new Instrumentation.ActivityResult(0, null);
                        }
                    };
                    final var incoming = new Intent(context, PurlActivity.class)
                            .putExtra(ViewUtils.URL_TO_PROCESS, "https://example.org/?utm_source=synthetic")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    try (final var scenario = ActivityScenario.<PurlActivity>launch(incoming);
                         final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
                        instrumentation.addMonitor(monitor);
                        try {
                            BoundedActivityAction.onActivity(scenario, activity -> {
                                ((EditText) activity.findViewById(R.id.base_url)).setText(URL.toString());
                                assertTrue(activity.findViewById(R.id.action_open_link).isShown());
                                assertNotNull(activity.findViewById(R.id.action_preview));
                                assertNotNull(activity.findViewById(R.id.action_copy));
                                assertNotNull(activity.findViewById(R.id.action_share));
                                assertNotNull(activity.findViewById(R.id.action_save));
                                assertTrue(launches.isEmpty());
                                activity.findViewById(R.id.action_open_link).performClick();
                                final Dialog browserSheet = sheet(activity);
                                if (browserSheet != null) {
                                    assertEquals("Route choice must not dispatch", 0, launches.size());
                                    browserSheet.findViewById(R.id.route_sheet_cancel).performClick();
                                    assertTrue("Cancel must dispatch nothing", launches.isEmpty());
                                    activity.findViewById(R.id.action_open_link).performClick();
                                    final Dialog second = sheet(activity);
                                    second.findViewById(R.id.route_choice_direct).performClick();
                                    second.findViewById(R.id.route_sheet_confirm).performClick();
                                }
                                assertEquals(1, launches.size());
                                final Intent opened = launches.get(0);
                                if (new ComponentName(context, ExplicitVisitActivity.class).equals(opened.getComponent())) {
                                    assertFixedViewer(opened, false); // no installed external browser
                                } else assertExternal(opened);
                                activity.findViewById(R.id.action_preview).performClick();
                                final Dialog previewSheet = sheet(activity);
                                if (previewSheet != null) previewSheet.findViewById(R.id.route_sheet_confirm).performClick();
                                assertEquals(2, launches.size());
                                final Intent preview = launches.get(1);
                                assertTrue("Original Open remains an in-app entry",
                                        new ComponentName(context, WebActivity.class).equals(preview.getComponent())
                                        || new ComponentName(context, ExplicitVisitActivity.class).equals(preview.getComponent()));
                                assertEquals(URL.toString(), preview.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                                assertFalse("Direct choice leaves global preference unchanged", SharedPreferencesUtils.isAppUseTor(context));
                            });
                            launches.clear();
                            scenario.recreate();
                            BoundedActivityAction.onActivity(scenario, activity -> {
                                assertTrue("Recreation must not replay Browser", launches.isEmpty());
                                ((EditText) activity.findViewById(R.id.base_url)).setText("");
                                activity.findViewById(R.id.action_open_link).performClick();
                                assertTrue("Empty output must not dispatch", launches.isEmpty());
                            });
                        } finally { instrumentation.removeMonitor(monitor); }
                    }
                }
        } finally {
            assertTrue(SharedPreferencesUtils.setAppUseTor(context, previousTor));
            assertTrue(SharedPreferencesUtils.updateAppearance(context, ignored -> previousAppearance));
        }
    }

    @Test
    public void explicitTorDispatchKeepsTorWhenSavedDefaultIsDirect() {
        final boolean previous = SharedPreferencesUtils.isAppUseTor(context);
        try {
            assertTrue(SharedPreferencesUtils.setAppUseTor(context, false));
            final var launches = new ArrayList<Intent>();
            RequestUtils.websiteVisitRequest(recordingContext(launches), URL.toString(), true);
            assertEquals(1, launches.size());
            assertFixedViewer(launches.get(0), true);
            assertFalse(SharedPreferencesUtils.isAppUseTor(context));
        } finally { assertTrue(SharedPreferencesUtils.setAppUseTor(context, previous)); }
    }

    @Test
    public void noBrowserFallbackKeepsExplicitDirectAgainstTorDefault() {
        org.junit.Assume.assumeTrue("Requires a controlled no-external-browser guest",
                ExternalBrowserUtils.createIntent(context, URL) == null);
        final boolean previous = SharedPreferencesUtils.isAppUseTor(context);
        try {
            assertTrue(SharedPreferencesUtils.setAppUseTor(context, true));
            final var launches = new ArrayList<Intent>();
            RequestUtils.websiteVisitRequest(recordingContext(launches), URL.toString(), false);
            assertEquals(1, launches.size());
            assertFixedViewer(launches.get(0), false);
            assertTrue(SharedPreferencesUtils.isAppUseTor(context));
        } finally { assertTrue(SharedPreferencesUtils.setAppUseTor(context, previous)); }
    }

    @Test
    public void onionStaysInOriginalEntryAndInvalidInputNeverDispatches() {
        final var launches = new ArrayList<Intent>();
        final String onion = "https://pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion/";
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            RequestUtils.websiteVisitRequest(recordingContext(launches), onion, false);
            RequestUtils.websiteVisitRequest(recordingContext(launches), "file:///synthetic", false);
        });
        assertEquals(1, launches.size());
        assertEquals(new ComponentName(context, WebActivity.class), launches.get(0).getComponent());
        assertEquals(onion, launches.get(0).getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
        assertFalse(launches.get(0).hasExtra(ExplicitVisitActivity.WITH_TOR));
    }

    private static Dialog sheet(PurlActivity activity) {
        try {
            final var field = PurlActivity.class.getDeclaredField("openSheet");
            field.setAccessible(true);
            final Dialog dialog = (Dialog) field.get(activity);
            return dialog != null && dialog.isShowing() ? dialog : null;
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private void assertFixedViewer(Intent intent, boolean tor) {
        assertEquals(new ComponentName(context, ExplicitVisitActivity.class), intent.getComponent());
        assertEquals(tor, intent.getBooleanExtra(ExplicitVisitActivity.WITH_TOR, !tor));
        assertEquals(URL.toString(), intent.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
    }

    private Context recordingContext(List<Intent> launches) {
        return new ContextWrapper(context) {
            @Override public void startActivity(Intent intent) { launches.add(new Intent(intent)); }
        };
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

    private void assertExternal(Intent intent) {
        if (Intent.ACTION_CHOOSER.equals(intent.getAction())) {
            assertExternal(intent.getParcelableExtra(Intent.EXTRA_INTENT));
            final var alternatives = intent.getParcelableArrayExtra(Intent.EXTRA_ALTERNATE_INTENTS);
            assertNotNull(alternatives);
            for (final var alternative : alternatives) assertExternal((Intent) alternative);
        } else {
            assertNotNull(intent.getComponent());
            assertFalse(context.getPackageName().equals(intent.getComponent().getPackageName()));
            assertEquals(URL.toString(), intent.getDataString());
        }
    }
}
