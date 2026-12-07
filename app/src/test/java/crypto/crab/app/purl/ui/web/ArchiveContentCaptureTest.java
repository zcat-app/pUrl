package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import org.junit.Test;

public final class ArchiveContentCaptureTest {
    private static final String GOOGLE = "com.google.android.webview";

    @Test public void keepsLegacyProvidersOnTheExistingBoundedPath() {
        assertFalse(ArchiveContentCapture.supports(GOOGLE, "83.0.4103.106"));
        assertFalse(ArchiveContentCapture.supports(GOOGLE, "133.0.6943.137"));
        assertFalse(ArchiveContentCapture.supports(GOOGLE, "150.0.7871.124"));
    }

    @Test public void usesTheContentPathAcrossSourceMatchedMilestonesAndPatchUpdates() {
        assertTrue(ArchiveContentCapture.supports(GOOGLE, "151.0.7922.138"));
        assertTrue(ArchiveContentCapture.supports(GOOGLE, "158.0.8127.92"));
        assertTrue(ArchiveContentCapture.supports(GOOGLE, "158.0.8127.107"));
        assertTrue(ArchiveContentCapture.supports("com.android.webview", "159.0.8154.33"));
    }

    @Test public void requiresKnownProviderAndRecognizableVersion() {
        assertFalse(ArchiveContentCapture.supports("other.webview", "158.0.8127.92"));
        assertFalse(ArchiveContentCapture.supports(GOOGLE, null));
        assertFalse(ArchiveContentCapture.supports(GOOGLE, "158"));
        assertFalse(ArchiveContentCapture.supports(GOOGLE, "158.invalid.8127.92"));
        assertFalse(ArchiveContentCapture.supports(GOOGLE, "9999999999.0.0.0"));
    }
}
