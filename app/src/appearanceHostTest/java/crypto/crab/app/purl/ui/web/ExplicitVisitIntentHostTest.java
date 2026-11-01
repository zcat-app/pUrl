package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.content.ComponentName;
import android.content.pm.ActivityInfo;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import crypto.crab.app.purl.i2p.I2pVisitActivity;
import crypto.crab.app.purl.utils.RequestUtils;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import static org.junit.Assert.*;

/** Entry construction only: no viewer is created, no native engine or route is started. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
public final class ExplicitVisitIntentHostTest {
    @Test public void ordinaryChoiceKeepsTheGlobalDefaultAndCreatesNoActivity() {
        final Application application = ApplicationProvider.getApplicationContext();
        final boolean saved = SharedPreferencesUtils.isAppUseTor(application);
        final String exactUrl = "https://example.com/p?a=1&a=2#fragment";
        for (boolean tor : new boolean[]{false, true}) {
            final var intent = RequestUtils.viewerIntent(application, exactUrl, tor);
            assertEquals(new ComponentName(application, ExplicitVisitActivity.class), intent.getComponent());
            assertEquals(exactUrl, intent.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
            assertTrue(intent.hasExtra(ExplicitVisitActivity.WITH_TOR));
            assertEquals(tor, intent.getBooleanExtra(ExplicitVisitActivity.WITH_TOR, !tor));
            assertEquals(saved, SharedPreferencesUtils.isAppUseTor(application));
            assertNull(Shadows.shadowOf(application).getNextStartedActivity());
        }
    }

    @Test public void specialOrInvalidTargetsCannotAcquireAnOrdinaryRouteOverride() {
        final Application application = ApplicationProvider.getApplicationContext();
        for (String url : new String[]{"http://demo.i2p/",
                "https://pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion/",
                "file:///no", "https://"}) {
            final var original = RequestUtils.viewerIntent(application, url);
            for (boolean tor : new boolean[]{false, true}) {
                final var selected = RequestUtils.viewerIntent(application, url, tor);
                assertEquals(original.getComponent(), selected.getComponent());
                assertFalse(selected.hasExtra(ExplicitVisitActivity.WITH_TOR));
                assertEquals(url, selected.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
            }
        }
        assertEquals(new ComponentName(application, I2pVisitActivity.class),
                RequestUtils.viewerIntent(application, "http://demo.i2p/", false).getComponent());
        assertNull(Shadows.shadowOf(application).getNextStartedActivity());
    }

    @Test public void ordinaryOverrideEntryRemainsInternalAndHandlesUiModeLocally() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final var entry = application.getPackageManager().getActivityInfo(
                new ComponentName(application, ExplicitVisitActivity.class), 0);
        assertFalse(entry.exported);
        assertTrue((entry.configChanges & ActivityInfo.CONFIG_UI_MODE) != 0);
    }
}
