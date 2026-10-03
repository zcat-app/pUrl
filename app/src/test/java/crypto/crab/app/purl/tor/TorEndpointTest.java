package crypto.crab.app.purl.tor;

import static org.junit.Assert.*;

import java.io.IOException;

import org.junit.Test;

public class TorEndpointTest {
    @Test public void discoversAnAlternatePortWithoutResolvingAHostname() throws Exception {
        var endpoint = TorEndpoint.parse("\"127.0.0.1:41927\"");
        assertFalse(endpoint.isUnresolved());
        assertArrayEquals(new byte[] {127, 0, 0, 1}, endpoint.getAddress().getAddress());
        assertEquals(41927, endpoint.getPort());
    }

    @Test public void acceptsIpv6LoopbackAndPrefersIpv4WhenBothAreAdvertised() throws Exception {
        var ipv6 = TorEndpoint.parse("\"[::1]:9051\"");
        assertEquals(16, ipv6.getAddress().getAddress().length);
        assertTrue(ipv6.getAddress().isLoopbackAddress());
        assertEquals(9051, ipv6.getPort());
        var both = TorEndpoint.parse("  \"[::1]:9051\" \"127.0.0.1:19050\" ");
        assertEquals(4, both.getAddress().getAddress().length);
        assertEquals(19050, both.getPort());
    }

    @Test public void rejectsMissingUntrustedOrMalformedListeners() {
        String[] invalid = {null, "", "   ", "127.0.0.1:9050", "\"localhost:9050\"",
                "\"0.0.0.0:9050\"", "\"192.0.2.1:9050\"", "\"[::]:9050\"",
                "\"127.0.0.1:0\"", "\"127.0.0.1:65536\"", "\"127.0.0.1:-1\"",
                "\"127.0.0.1:9050\"garbage", "prefix\"127.0.0.1:9050\"",
                "\"127.0.0.1:9050\" \"192.0.2.1:9050\"",
                "\"127.0.0.1:9050\"\"127.0.0.1:9051\"", "\"unix:/tmp/socks\""};
        for (var value : invalid) {
            assertThrows(String.valueOf(value), IOException.class, () -> TorEndpoint.parse(value));
        }
    }

    @Test public void selectsFirstOfMultipleValidIpv4Listeners() throws Exception {
        var endpoint = TorEndpoint.parse("\"127.0.0.1:65535\" \"127.0.0.1:1\"");
        assertEquals(65535, endpoint.getPort());
    }
}
