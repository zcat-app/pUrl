package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import org.junit.Test;

public final class ArchiveContentCaptureTest {
    private static final String GOOGLE = "com.google.android.webview";

    @Test public void keepsLegacyProvidersOnTheExistingBoundedPath() {
        assertFalse(ArchiveContentCapture.supports(GOOGLE, "83.0.4103.106"));
        assertFalse(ArchiveContentCapture.supports(GOOGLE, "133.0.6943.137"));
        assertFalse(ArchiveContentCapture.supports(GOOGLE, "150.0.7871.124"));
        assertFalse(ArchiveContentCapture.supports("app.vanadium.webview", "150.0.7871.124"));
        assertFalse(ArchiveContentCapture.supports("us.spotco.mulch_wv", "150.0.7871.124-beta"));
    }

    @Test public void usesTheContentPathAcrossChromium151ProvidersAndVersionSuffixes() {
        assertTrue(ArchiveContentCapture.supports(GOOGLE, "151.0.7922.138"));
        assertTrue(ArchiveContentCapture.supports(GOOGLE, "158.0.8127.92"));
        assertTrue(ArchiveContentCapture.supports(GOOGLE, "158.0.8127.107"));
        assertTrue(ArchiveContentCapture.supports("com.android.webview", "159.0.8154.33"));
        assertTrue(ArchiveContentCapture.supports("app.vanadium.webview", "151.0.7922.138"));
        assertTrue(ArchiveContentCapture.supports("app.vanadium.webview", "151.0.7922.138.0"));
        assertTrue(ArchiveContentCapture.supports("us.spotco.mulch_wv", "152.0.7990.12-beta"));
        assertTrue(ArchiveContentCapture.supports("org.cromite.webview", "158.0.8127.92+cromite"));
        assertTrue(ArchiveContentCapture.supports("com.oem.webview", "159.0.8154.33 (arm64)"));
    }

    @Test public void requiresNonBlankProviderAndRecognizableVersion() {
        assertFalse(ArchiveContentCapture.supports(null, "158.0.8127.92"));
        assertFalse(ArchiveContentCapture.supports("", "158.0.8127.92"));
        assertFalse(ArchiveContentCapture.supports("   ", "158.0.8127.92"));
        assertFalse(ArchiveContentCapture.supports(GOOGLE, null));
        assertFalse(ArchiveContentCapture.supports(GOOGLE, "158"));
        assertFalse(ArchiveContentCapture.supports(GOOGLE, "158.invalid.8127.92"));
        assertFalse(ArchiveContentCapture.supports(GOOGLE, "9999999999.0.0.0"));
        assertFalse(ArchiveContentCapture.supports(GOOGLE, "158.0.8127.92\nextra"));
    }
}
