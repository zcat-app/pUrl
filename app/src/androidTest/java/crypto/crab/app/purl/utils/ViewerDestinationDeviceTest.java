package crypto.crab.app.purl.utils;

import static crypto.crab.app.purl.utils.ViewerDestination.Kind.*;
import static org.junit.Assert.*;

import android.os.Build;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

/** Execute on the actual API26 minimum device as well as the current device.
 * These local parser/checksum checks establish neither Tor readiness nor onion reachability.
 */
@RunWith(AndroidJUnit4.class)
public class ViewerDestinationDeviceTest {
    @Test public void publishedChecksumVectorsAndRefusalsUseProductionDigestOnDevice() {
        assertTrue("Minimum supported API", Build.VERSION.SDK_INT >= 26);
        for (final var host : new String[]{
                "pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion",
                "sp3k262uwy4r2k3ycr5awluarykdpag6a7y33jxop4cs2lu5uz5sseqd.onion",
                "xa4r2iadxm55fbnqgwwi5mymqdcofiu3w6rpbtqn7b2dyn7mgwj64jyd.onion"
        }) {
            final var nativeDestination = ViewerDestination.classifyHost("NEWS." + host + ".");
            final var urlDestination = ViewerDestination.classifyUrl("HTTP://NEWS." + host + ".:80/");
            assertEquals(ONION, nativeDestination.kind());
            assertEquals(nativeDestination.kind(), urlDestination.kind());
            assertEquals(nativeDestination.host(), urlDestination.host());
            assertFalse(urlDestination.permits(false));
            assertTrue(urlDestination.permits(true));
        }
        for (final var host : new String[]{
                "pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4psaryd.onion",
                "pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4p2jxyc.onion",
                "3g2upl4pq6kufc4m.onion", "example\u3002onion", "site.\uff49\uff12\uff50"
        }) {
            assertEquals(INVALID, ViewerDestination.classifyHost(host).kind());
            assertEquals(INVALID, ViewerDestination.classifyUrl("https://" + host + "/").kind());
        }
        assertEquals("xn--bcher-kva.example", ViewerDestination.classifyHost("bücher.example").host());
        assertEquals(ORDINARY, ViewerDestination.classifyHost("2001:db8::1").kind());
        assertEquals(ORDINARY, ViewerDestination.classifyUrl("https://[2001:db8::1]/").kind());
        assertEquals(UNSUPPORTED_I2P, ViewerDestination.classifyUrl("https://site.i2p/").kind());
    }
}
