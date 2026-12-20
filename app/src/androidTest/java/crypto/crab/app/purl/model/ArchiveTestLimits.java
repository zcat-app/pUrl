package crypto.crab.app.purl.model;

import androidx.test.platform.app.InstrumentationRegistry;

/** A requested fixture size must match the installed app's persisted policy. */
public final class ArchiveTestLimits {
    private ArchiveTestLimits() {}
    public static ArchiveLimits profile(int mib) throws java.io.IOException {
        var limits = ArchiveLimitSettings.snapshot(InstrumentationRegistry.getInstrumentation().getTargetContext());
        org.junit.Assert.assertEquals(mib * 1024 * 1024, limits.inputBytes);
        return limits;
    }
}
