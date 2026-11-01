package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.content.Intent;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import crypto.crab.app.purl.utils.RequestUtils;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import static org.junit.Assert.*;

/**
 * Inert policy projection of the real {@link ExplicitVisitActivity}: the object is constructed and given an Intent
 * but never created, so no renderer, route, native controller, provider or network is touched.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
public final class ExplicitVisitPolicyHostTest {
    private static ExplicitVisitActivity with(final Intent intent) {
        // attachBaseContext applies the stored app language; a fresh host preference store has none.
        SharedPreferencesUtils.setAppLanguage(androidx.test.core.app.ApplicationProvider.<Application>getApplicationContext(), "en");
        final var activity = Robolectric.buildActivity(ExplicitVisitActivity.class).get();
        activity.setIntent(intent);
        return activity;
    }

    @Test public void chosenRouteIsTheCallersExtraNotTheGlobalPreference() {
        final Application application = androidx.test.core.app.ApplicationProvider.getApplicationContext();
        final String url = "https://example.com/p?a=1&a=2#f";
        for (boolean globalTor : new boolean[]{false, true}) {
            SharedPreferencesUtils.setAppUseTor(application, globalTor);
            for (boolean chosen : new boolean[]{false, true}) {
                final var activity = with(RequestUtils.viewerIntent(application, url, chosen));
                assertEquals(chosen, activity.initialTorSelection());
                assertTrue(activity.initialEntryAllowed());
                assertEquals(globalTor, SharedPreferencesUtils.isAppUseTor(application)); // never rewritten
            }
        }
    }

    @Test public void missingExtraRoutesToTorButIsNeverAdmitted() {
        final Application application = androidx.test.core.app.ApplicationProvider.getApplicationContext();
        final var activity = with(new Intent(application, ExplicitVisitActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, "https://example.com/"));
        assertTrue(activity.initialTorSelection()); // documented default; entry stays refused below
        assertFalse(activity.initialEntryAllowed());
    }

    @Test public void nonOrdinaryOrMissingDestinationsAreRefusedEvenWithAnExtra() {
        final Application application = androidx.test.core.app.ApplicationProvider.getApplicationContext();
        final String[] urls = {"http://demo.i2p/", "https://pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion/",
                "file:///no", "https://", "", null};
        for (String url : urls) for (boolean tor : new boolean[]{false, true}) {
            final var intent = new Intent(application, ExplicitVisitActivity.class)
                    .putExtra(ExplicitVisitActivity.WITH_TOR, tor);
            if (url != null) intent.putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, url);
            assertFalse(String.valueOf(url), with(intent).initialEntryAllowed());
        }
    }

    @Test public void recreatedActivityKeepsExactUrlAndRouteExtrasUnchanged() {
        final Application application = androidx.test.core.app.ApplicationProvider.getApplicationContext();
        final String url = "https://example.com/a?b=1#c";
        final var intent = RequestUtils.viewerIntent(application, url, false);
        final var first = with(intent);
        final var second = with(new Intent(first.getIntent())); // configuration recreation reuses the launch Intent
        assertEquals(url, second.getIntent().getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
        assertFalse(second.initialTorSelection());
        assertTrue(second.initialEntryAllowed());
    }

    /**
     * The subclass owns no surface: every visible state (route pill, Direct/Tor panel, consents, console, debugger,
     * import/archive) is drawn by WebActivity from its own isTorEnabled, so the Direct/Tor scenes of the viewer scene
     * tests are the same views this entry shows. This pins that fact so a future own view cannot slip by unreviewed.
     */
    @Test public void subclassDeclaresOnlyThePolicyAndNoSurfaceOfItsOwn() {
        final var methods = new java.util.TreeSet<String>();
        for (var m : ExplicitVisitActivity.class.getDeclaredMethods()) methods.add(m.getName());
        assertEquals(java.util.Set.of("initialTorSelection", "initialEntryAllowed"), methods);
        final var fields = new java.util.TreeSet<String>();
        for (var fl : ExplicitVisitActivity.class.getDeclaredFields()) fields.add(fl.getName());
        assertEquals(java.util.Set.of("WITH_TOR"), fields);
        assertEquals(WebActivity.class, ExplicitVisitActivity.class.getSuperclass());
    }
}
