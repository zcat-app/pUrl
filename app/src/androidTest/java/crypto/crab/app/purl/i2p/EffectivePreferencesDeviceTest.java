package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import crypto.crab.app.purl.utils.SharedPreferencesUtils;

@RunWith(AndroidJUnit4.class)
public final class EffectivePreferencesDeviceTest {
    @Test public void scriptChangeEscapesLegacyComparisonButChangesEffectiveSnapshot() {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        var legacy = new java.util.HashMap<>(SharedPreferencesUtils.getSharedPreferences(context).getAll());
        var before = EffectivePreferences.read(context);
        try {
            assertTrue(SharedPreferencesUtils.setAppUseJavascript(context, !before.scripts()));
            assertEquals(legacy, SharedPreferencesUtils.getSharedPreferences(context).getAll());
            assertNotEquals(before, EffectivePreferences.read(context));
        } finally {
            assertTrue(SharedPreferencesUtils.setAppUseJavascript(context, before.scripts()));
            assertEquals(before, EffectivePreferences.read(context));
        }
    }
}
