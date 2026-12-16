package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;

import android.content.Context;

import crypto.crab.app.purl.utils.SharedPreferencesUtils;

/** The legacy map no longer witnesses changes to the four browsing authorities. */
record EffectivePreferences(boolean tor, boolean scripts, boolean safe, String language) {
    static EffectivePreferences read(Context context) {
        assertFalse(SharedPreferencesUtils.didBrowsingLoadFail(context));
        return new EffectivePreferences(SharedPreferencesUtils.isAppUseTor(context),
                SharedPreferencesUtils.isAppUseJavascript(context),
                SharedPreferencesUtils.isAppUseSafeBrowsing(context),
                SharedPreferencesUtils.getAppLanguage(context));
    }

    void checkScriptsOff(Context context) {
        assertEquals(new EffectivePreferences(tor, false, safe, language), read(context));
    }

    void restoreScripts(Context context) {
        try {
            checkScriptsOff(context);
        } finally {
            assertTrue(SharedPreferencesUtils.setAppUseJavascript(context, scripts));
            assertEquals(this, read(context));
        }
    }
}
