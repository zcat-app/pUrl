package crypto.crab.app.purl.tor;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.JUnitCore;
import org.junit.runner.Request;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicInteger;

import crypto.crab.app.purl.utils.SharedPreferencesUtils;

/** Actual JUnit setup-failure cleanup, without creating viewers or network fixtures. */
@RunWith(AndroidJUnit4.class)
@IsolatedTorProbe
public class TorPrivacyPreflightTest {
    @Test public void rejectedPreflightPreservesEnabledPreferences() {
        assumeTrue("Requires isolated P-041 preference-preservation opt-in", "true".equals(
                InstrumentationRegistry.getArguments().getString("purlPrivacyProbe")));
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(context),
                oldJs = SharedPreferencesUtils.isAppUseJavascript(context),
                oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        try {
            assertTrue(SharedPreferencesUtils.setAppUseTor(context, true));
            assertTrue(SharedPreferencesUtils.setAppUseJavascript(context, true));
            assertTrue(SharedPreferencesUtils.setAppUseSafeBrowsing(context, true));
            RejectedProbe.preflight.set(0); RejectedProbe.after.set(0); RejectedProbe.body.set(0);
            final var result = new JUnitCore().run(Request.method(RejectedProbe.class, "bodyMustNotRun"));
            assertEquals(1, result.getRunCount());
            assertEquals(1, result.getFailureCount());
            assertEquals("Intentional fixture policy rejection", result.getFailures().get(0).getException().getMessage());
            assertEquals(1, RejectedProbe.preflight.get());
            assertEquals("JUnit must run the actual teardown after rejected setup", 1, RejectedProbe.after.get());
            assertEquals("Rejected preflight must not run the fixture body", 0, RejectedProbe.body.get());
            assertTrue("Tor preference changed by rejected preflight", SharedPreferencesUtils.isAppUseTor(context));
            assertTrue("JavaScript preference changed by rejected preflight", SharedPreferencesUtils.isAppUseJavascript(context));
            assertTrue("Safe Browsing preference changed by rejected preflight", SharedPreferencesUtils.isAppUseSafeBrowsing(context));
        } finally {
            SharedPreferencesUtils.setAppUseTor(context, oldTor);
            SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
        }
    }

    @RunWith(AndroidJUnit4.class)
    @IsolatedTorProbe
    public static class RejectedProbe extends TorPrivacyMeasurementTest {
        static final AtomicInteger preflight = new AtomicInteger(), after = new AtomicInteger(), body = new AtomicInteger();
        @Override protected void verifyFixtureOverlay() {
            preflight.incrementAndGet();
            fail("Intentional fixture policy rejection");
        }
        @Test public void bodyMustNotRun() { body.incrementAndGet(); }
        @Override @After public void tearDown() throws Exception {
            try { super.tearDown(); }
            finally { after.incrementAndGet(); }
        }
    }
}
