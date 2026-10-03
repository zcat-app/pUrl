package crypto.crab.app.purl.utils;

import java.net.InetSocketAddress;
import java.net.Proxy;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;

/** HTTP clients; a Tor proxy configuration alone is not a readiness guarantee. */
public final class TorUtils {
    private static final int CONNECTION_TIMEOUT = 45;
    private static final int READ_TIMEOUT = 30;
    private static final int WRITE_TIMEOUT = 30;

    private static volatile OkHttpClient httpClientNoTor = createClient(null);
    // Kept for the transport-only regression and existing callers. Browsing must
    // obtain its discovered, verified endpoint through TorController.
    private static volatile OkHttpClient httpClientWithTor = createTorClient(new InetSocketAddress("127.0.0.1", 9050));

    public static OkHttpClient getHttpClient(final boolean withTor) {
        return withTor ? httpClientWithTor : httpClientNoTor;
    }

    /** Initialize synchronously: literal loopback addresses require no DNS or I/O. */
    public static void createHttpClientsInThread(final boolean isTorTurnedOn) {
        getHttpClient(false);
        getHttpClient(true);
    }

    /** Build an explicitly proxied client; the caller must establish Tor readiness. */
    public static OkHttpClient createTorClient(final InetSocketAddress endpoint) {
        if (endpoint == null || endpoint.isUnresolved() || !endpoint.getAddress().isLoopbackAddress()
                || endpoint.getPort() < 1) {
            throw new IllegalArgumentException("Invalid Tor endpoint");
        }
        return createClient(new Proxy(Proxy.Type.SOCKS, endpoint));
    }

    private static OkHttpClient createClient(final Proxy proxy) {
        return new OkHttpClient.Builder()
                .proxy(proxy)
                .connectTimeout(CONNECTION_TIMEOUT, TimeUnit.SECONDS)
                .readTimeout(READ_TIMEOUT, TimeUnit.SECONDS)
                .writeTimeout(WRITE_TIMEOUT, TimeUnit.SECONDS)
                .build();
    }

    private TorUtils() { }
}
