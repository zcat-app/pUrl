package crypto.crab.app.purl.ui.web;

import android.content.ComponentName;
import android.content.pm.ActivityInfo;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import crypto.crab.app.purl.utils.RequestUtils;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import static org.junit.Assert.*;

/** Local entry construction/manifest checks. Does not establish native route runtime acceptance. */
@RunWith(AndroidJUnit4.class)
public final class ExplicitVisitEntryTest {
    @Test public void creatingAnOrdinaryOverrideDoesNotChangeTheSavedDefault() {
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final boolean old = SharedPreferencesUtils.isAppUseTor(context);
        for (boolean tor : new boolean[]{true, false}) {
            final var intent = RequestUtils.viewerIntent(context, "https://example.com/", tor);
            assertEquals(new ComponentName(context, ExplicitVisitActivity.class), intent.getComponent());
            assertEquals(tor, intent.getBooleanExtra(ExplicitVisitActivity.WITH_TOR, !tor));
            assertEquals(old, SharedPreferencesUtils.isAppUseTor(context));
        }
    }
    @Test public void optionalRouteEntryIsNotExportedAndSpecialDestinationsKeepTheirOriginalEntry() throws Exception {
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final var info = context.getPackageManager().getActivityInfo(new ComponentName(context, ExplicitVisitActivity.class), 0);
        assertFalse(info.exported);
        assertTrue((info.configChanges & ActivityInfo.CONFIG_UI_MODE) != 0);
        for (String url : new String[]{"http://demo.i2p/", "https://pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion/", "file:///no"}) {
            final var original = RequestUtils.viewerIntent(context, url);
            final var selected = RequestUtils.viewerIntent(context, url, false);
            assertEquals(original.getComponent(), selected.getComponent());
            assertFalse(selected.hasExtra(ExplicitVisitActivity.WITH_TOR));
        }
    }
}
