package crypto.crab.app.purl.httpbounds;

import static org.junit.Assert.*;
import android.os.Build;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import okhttp3.internal.platform.Platform;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Approved emulator-only complete-client experiment; no ordinary source membership. */
@IsolatedTorProbe @RunWith(AndroidJUnit4.class)
public final class HttpBoundsDeviceTest {
    private static byte[] bounded(java.io.InputStream input, int maximum) throws java.io.IOException {
        final var bytes = new java.io.ByteArrayOutputStream();
        final var buffer = new byte[4096];
        while (bytes.size() <= maximum) {
            final int count = input.read(buffer, 0, Math.min(buffer.length, maximum + 1 - bytes.size()));
            if (count < 0) return bytes.toByteArray();
            if (count == 0) throw new java.io.IOException("Owned asset made no progress");
            bytes.write(buffer, 0, count);
        }
        throw new java.io.IOException("Owned asset bound");
    }
    @Before public void exactDiagnosticAdmission() throws Exception {
        assertEquals("true", InstrumentationRegistry.getArguments().getString("purlHttpBoundsTrial"));
        assertTrue(Build.VERSION.SDK_INT == 30 || Build.VERSION.SDK_INT == 36);
        assertEquals("x86_64", Build.SUPPORTED_ABIS[0]);
        assertTrue(android.os.Process.is64Bit());
        assertEquals(4096, android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE));
        assertEquals("ranchu", Build.HARDWARE);
        assertEquals("okhttp3.internal.platform.Android10Platform", Platform.get().getClass().getName());
        try (final var input = InstrumentationRegistry.getInstrumentation().getTargetContext().getAssets()
                .open("p053-http-bounds-trial.json")) {
            final var bytes = bounded(input, 4096);
            final var marker = new JSONObject(new String(bytes, java.nio.charset.StandardCharsets.UTF_8));
            assertTrue(marker.getBoolean("diagnosticOnly"));
            assertEquals(174, marker.getInt("sourceFiles")); assertEquals(405, marker.getInt("classes"));
            assertFalse(marker.getBoolean("androidStubsPackaged"));
        }
        // Actual packaged public-suffix data, not merely an AAR resource inventory.
        try (final var input = InstrumentationRegistry.getInstrumentation().getTargetContext().getAssets()
                .open("PublicSuffixDatabase.list")) {
            assertEquals(132737, bounded(input, 132737).length);
        }
        android.util.Log.i("PurlHttpBounds053", "sdk=" + Build.VERSION.SDK_INT
                + " platform=" + Platform.get().getClass().getName() + " process64=true pageSize=4096");
    }
    @Test public void hpackFieldLimitOverTls() throws Exception { new AndroidTlsBoundsProbe().run("hpack"); }
    @Test public void queuedHeaderLimitOverTls() throws Exception { new AndroidTlsBoundsProbe().run("headers"); }
    @Test public void headerCharacterLimitOverTls() throws Exception { new AndroidTlsBoundsProbe().run("characters"); }
    @Test public void dataWindowLimitOverTls() throws Exception { new AndroidTlsBoundsProbe().run("data"); }
    @Test public void controlTaskLimitOverTls() throws Exception { new AndroidTlsBoundsProbe().run("control"); }
    @Test public void pushRefusedOverTls() throws Exception { new AndroidTlsBoundsProbe().run("push"); }
    @Test public void defaultHttp2PreservedOverTls() throws Exception { new AndroidTlsBoundsProbe().run("default"); }
    @Test public void exactHttp1BodyOverTls() throws Exception { new AndroidTlsBoundsProbe().run("http1"); }
    @Test public void wrongHostnameRefused() throws Exception { new AndroidTlsBoundsProbe().rejectedTls(true); }
    @Test public void untrustedCertificateRefused() throws Exception { new AndroidTlsBoundsProbe().rejectedTls(false); }
}
