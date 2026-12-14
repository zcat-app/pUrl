package crypto.crab.app.purl.ui.web;

import android.net.ConnectivityManager;
import android.os.Build;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

/** Opt-in, offline disposable guest with actual system font scale 2.0 and purlLiveTickSkin=CLEAR or ZORRO. */
@IsolatedTorProbe
@RunWith(AndroidJUnit4.class)
public final class LiveTickDeviceTest {
    @Test public void receiveTicks() throws Exception { exercise(true); }
    @Test public void sendTicks() throws Exception { exercise(false); }

    private void exercise(boolean receive) throws Exception {
        final var context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("ranchu",Build.HARDWARE);
        assertEquals("x86_64",Build.SUPPORTED_ABIS[0]);
        assertNull(context.getSystemService(ConnectivityManager.class).getActiveNetwork());
        final var name=InstrumentationRegistry.getArguments().getString("purlLiveTickSkin");
        assertNotNull("Specify purlLiveTickSkin=CLEAR or ZORRO",name);
        final var skin=Appearance.Skin.valueOf(name);
        final var original=SharedPreferencesUtils.getAppearance(context);
        final var fixture=new LiveDeliveryDeviceTest();
        try {
            assertTrue(SharedPreferencesUtils.updateAppearance(context,current->current.select(skin)));
            fixture.isolatedTick(receive,skin==Appearance.Skin.ZORRO);
        } finally {
            try { fixture.cleanup(); }
            finally { assertTrue(SharedPreferencesUtils.updateAppearance(context,current->original)); }
        }
    }
}
