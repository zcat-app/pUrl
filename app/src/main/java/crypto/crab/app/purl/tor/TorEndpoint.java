package crypto.crab.app.purl.tor;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.regex.Pattern;

/** Parses Tor GETINFO net/listeners/socks without resolving any hostname. */
final class TorEndpoint {
    private static final Pattern LISTENER = Pattern.compile("\"(127\\.0\\.0\\.1|\\[::1\\]):([0-9]{1,5})\"");

    static InetSocketAddress parse(final String listeners) throws IOException {
        if (listeners == null || listeners.trim().isEmpty()) {
            throw new IOException("Tor SOCKS listener unavailable");
        }
        var matcher = LISTENER.matcher(listeners);
        int end = 0;
        InetSocketAddress selected = null;
        while (matcher.find()) {
            String separator = listeners.substring(end, matcher.start());
            if (!separator.trim().isEmpty() || (selected != null && separator.isEmpty())) {
                throw new IOException("Invalid Tor SOCKS listener");
            }
            int port = Integer.parseInt(matcher.group(2));
            if (port < 1 || port > 65535) {
                throw new IOException("Invalid Tor SOCKS listener");
            }
            boolean ipv4 = "127.0.0.1".equals(matcher.group(1));
            byte[] address = ipv4 ? new byte[] {127, 0, 0, 1} : new byte[16];
            if (!ipv4) address[15] = 1;
            var endpoint = new InetSocketAddress(InetAddress.getByAddress(address), port);
            if (selected == null || (ipv4 && selected.getAddress().getAddress().length != 4)) {
                selected = endpoint;
            }
            end = matcher.end();
        }
        if (selected == null || !listeners.substring(end).trim().isEmpty()) {
            throw new IOException("Invalid Tor SOCKS listener");
        }
        return selected;
    }

    private TorEndpoint() { }
}
