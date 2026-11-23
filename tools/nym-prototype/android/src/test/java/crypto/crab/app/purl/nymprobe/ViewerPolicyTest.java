package crypto.crab.app.purl.nymprobe;

import java.io.IOException;
import java.net.URI;
import org.junit.Test;
import static org.junit.Assert.*;

public class ViewerPolicyTest {
    @Test public void onlySelectedHttpsDestinationsAndPorts() throws Exception {
        assertEquals("zecsite.org", ViewerPolicy.admit("https://zecsite.org/").getHost());
        assertEquals("api.ipify.org", ViewerPolicy.connectHost("api.ipify.org:443"));
        for (String url : new String[]{"http://zecsite.org/", "https://zecsite.org:80/", "https://127.0.0.1/",
                "https://10.0.0.1/", "https://[::1]/", "https://localhost/", "https://a.local/",
                "https://a.onion/", "https://a.i2p/", "https://zecsite.org.evil.invalid/",
                "https://zecsite.org@127.0.0.1/", "https://user@zecsite.org/", "https://zecsite.org./"}) {
            assertThrows(url, IOException.class, () -> ViewerPolicy.admit(url));
        }
    }
    @Test public void everyRedirectIsReclassifiedBeforeTransport() throws Exception {
        URI start = ViewerPolicy.admit("https://zecsite.org/default/en");
        assertEquals("/default/en/", ViewerPolicy.redirect(start, "/default/en/").getPath());
        assertEquals("api.ipify.org", ViewerPolicy.redirect(start, "https://api.ipify.org?format=json").getHost());
        for (String location : new String[]{"//127.0.0.1/", "http://zecsite.org/", "https://a.onion/",
                "https://a.i2p/", "//api.ipify.org:444/", "//localhost/", "//example.invalid/"}) {
            assertThrows(IOException.class, () -> ViewerPolicy.redirect(start, location));
        }
    }
    @Test public void connectCannotSmugglePathCredentialsOrWrongPort() {
        for (String authority : new String[]{"zecsite.org:443/x", "x@zecsite.org:443", "zecsite.org:80",
                "127.0.0.1:443", "zecsite.org:443?x", "zecsite.org:443#x", "zecsite.org"}) {
            assertThrows(IOException.class, () -> ViewerPolicy.connectHost(authority));
        }
    }
    @Test public void nativeRedirectRetainsItsOwnFreshRequestIdentity() throws Exception {
        String original="https://zecsite.org/default/en?id=old";
        String fresh="https://zecsite.org/default/en?id=new";
        assertEquals("https://zecsite.org/default/en/?id=new",ViewerPolicy.equivalentRedirect(original,
                "https://zecsite.org/default/en/?id=old",fresh));
        assertEquals("https://zecsite.org/default/en/",ViewerPolicy.equivalentRedirect(original,
                "https://zecsite.org/default/en/",fresh));
        assertThrows(IOException.class, () -> ViewerPolicy.equivalentRedirect(original,
                "https://zecsite.org/default/en/?id=unexpected",fresh));
    }
}
