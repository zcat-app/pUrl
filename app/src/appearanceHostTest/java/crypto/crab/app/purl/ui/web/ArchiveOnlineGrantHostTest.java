package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import androidx.test.core.app.ApplicationProvider;
import java.io.IOException;
import java.util.ArrayList;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;
import crypto.crab.app.purl.i2p.I2pVisitActivity;
import static org.junit.Assert.*;

/** Read-only checks of the real process-local launch registry. No viewer, route, native engine or network is created. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
public final class ArchiveOnlineGrantHostTest {
    private static final String WEB = "https://example.com/p?a=1&a=2#fragment";
    private static final String EEP = "http://demo.i2p/";

    @Test public void directEntryIsFixedRouteAndCarriesNoPreferenceOrPendingStart() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final Intent intent = ArchiveOnlineActivity.intent(application, WEB, NativeRouteIdentity.Policy.DIRECT_HTTP, null);
        try {
            assertEquals(new ComponentName(application, ArchiveOnlineActivity.class), intent.getComponent());
            assertEquals(WEB, intent.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
            assertTrue(intent.hasExtra("crypto.crab.app.purl.archive.ROUTE_TOR"));
            assertFalse(intent.getBooleanExtra("crypto.crab.app.purl.archive.ROUTE_TOR", true));
            assertFalse(intent.hasExtra("crypto.crab.app.purl.archive.I2P_ENTRY"));
            assertTrue(ArchiveOnlineActivity.isArchiveEntry(intent));
            assertFalse(ArchiveOnlineActivity.isArchiveEntry(new Intent()));
            assertNull("A Direct grant is not an I2P entry", ArchiveOnlineActivity.consumeI2pEntry(intent));
            assertNull("The refused attempt still consumed the grant", ArchiveOnlineActivity.consumeI2pEntry(intent));
            assertNull(Shadows.shadowOf(application).getNextStartedActivity());
        } finally { ArchiveOnlineActivity.revoke(intent); }
    }

    @Test public void torEntryRefusesWithoutACurrentReadyRouteAndNeverFallsBackToDirect() {
        final Application application = ApplicationProvider.getApplicationContext();
        try {
            ArchiveOnlineActivity.intent(application, WEB, NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION, null);
            fail("Tor policy without a ready route must be refused");
        } catch (IOException expected) { /* no fallback intent exists */ }
    }

    @Test public void unsupportedDestinationsAreRefusedForEveryPolicy() {
        final Application application = ApplicationProvider.getApplicationContext();
        for (String url : new String[]{"file:///no", "https://", "http://demo.i2p/"}) {
            try {
                ArchiveOnlineActivity.intent(application, url, NativeRouteIdentity.Policy.DIRECT_HTTP, null);
                fail("Direct must refuse " + url);
            } catch (IOException expected) { /* refused */ }
        }
        try {
            ArchiveOnlineActivity.intent(application, WEB, NativeRouteIdentity.Policy.I2P_ONLY, null);
            fail("I2P policy must refuse an ordinary web destination");
        } catch (IOException expected) { /* refused */ }
    }

    @Test public void i2pEntryIsOneUseAndAuthorizesNoRouteStartOrLoad() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final Intent intent = ArchiveOnlineActivity.intent(application, EEP, NativeRouteIdentity.Policy.I2P_ONLY, null);
        assertEquals(new ComponentName(application, I2pVisitActivity.class), intent.getComponent());
        assertTrue(intent.getBooleanExtra("crypto.crab.app.purl.archive.I2P_ENTRY", false));
        assertFalse("An I2P ticket never carries a route flag", intent.hasExtra("crypto.crab.app.purl.archive.ROUTE_TOR"));
        final var entry = ArchiveOnlineActivity.consumeI2pEntry(intent);
        assertNotNull(entry);
        assertTrue(entry.matches(intent));
        assertNull("Second consumption must fail", ArchiveOnlineActivity.consumeI2pEntry(intent));
        assertTrue("Retained object still recognizes its own intent after recreation", entry.matches(intent));
        final Intent other = new Intent(intent).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, "http://other.i2p/");
        assertFalse(entry.matches(other));
        assertFalse(entry.matches(new Intent(intent).putExtra("crypto.crab.app.purl.archive.LAUNCH_RECEIPT", "x")));
        assertFalse(entry.matches(new Intent(intent).putExtra("crypto.crab.app.purl.archive.ROUTE_TOR", true)));
        assertFalse(entry.matches(new Intent(intent).setComponent(new ComponentName(application, ArchiveOnlineActivity.class))));
        assertFalse(entry.matches(null));
    }

    @Test public void mutatedRevokedAndExpiredReceiptsAreRefused() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final Intent mutated = ArchiveOnlineActivity.intent(application, EEP, NativeRouteIdentity.Policy.I2P_ONLY, null);
        mutated.putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, "http://other.i2p/");
        assertNull(ArchiveOnlineActivity.consumeI2pEntry(mutated));
        final Intent revoked = ArchiveOnlineActivity.intent(application, EEP, NativeRouteIdentity.Policy.I2P_ONLY, null);
        ArchiveOnlineActivity.revoke(revoked);
        assertNull(ArchiveOnlineActivity.consumeI2pEntry(revoked));
        final Intent expired = ArchiveOnlineActivity.intent(application, EEP, NativeRouteIdentity.Policy.I2P_ONLY, null);
        ShadowLooper.idleMainLooper(29_900, TimeUnit.MILLISECONDS);
        final Intent late = new Intent(expired);
        ShadowLooper.idleMainLooper(200, TimeUnit.MILLISECONDS);
        assertNull("A receipt older than 30 seconds is refused", ArchiveOnlineActivity.consumeI2pEntry(late));
    }

    @Test public void registryIsBoundedToSixteenAndFreesCapacityOnRevoke() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final var held = new ArrayList<Intent>();
        try {
            for (int i = 0; i < 16; i++) held.add(ArchiveOnlineActivity.intent(application, WEB, NativeRouteIdentity.Policy.DIRECT_HTTP, null));
            try {
                ArchiveOnlineActivity.intent(application, WEB, NativeRouteIdentity.Policy.DIRECT_HTTP, null);
                fail("The seventeenth confirmation must be refused");
            } catch (IOException expected) { /* capacity */ }
            ArchiveOnlineActivity.revoke(held.remove(0));
            held.add(ArchiveOnlineActivity.intent(application, WEB, NativeRouteIdentity.Policy.DIRECT_HTTP, null));
        } finally { for (Intent intent : held) ArchiveOnlineActivity.revoke(intent); }
    }

    @Test public void viewerEntryStaysInternalAndHandlesUiModeLocally() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final var info = application.getPackageManager().getActivityInfo(new ComponentName(application, ArchiveOnlineActivity.class), 0);
        assertFalse(info.exported);
        assertTrue((info.configChanges & ActivityInfo.CONFIG_UI_MODE) != 0);
    }
}
