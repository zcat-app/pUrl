package crypto.crab.app.purl.utils;

import java.net.InetSocketAddress;
import java.net.Proxy;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.logging.HttpLoggingInterceptor;

/**
 * Util class for HTTP and Tor client setup
 */
public final class TorUtils {

    private static final int CONNECTION_TIMEOUT = 45;
    private static final int READ_TIMEOUT = 30;
    private static final int WRITE_TIMEOUT = 30;

    private static Proxy torProxy;
    private static OkHttpClient httpClientWithTor;
    private static OkHttpClient httpClientNoTor;

    /**
     * Get HTTP client instance. If {@code withTor} is true, return Tor instance (with SOCKS proxy),
     * else return usual HTTP instance.
     *
     * @param withTor
     * @return {@link OkHttpClient}
     */
    public static OkHttpClient getHttpClient(boolean withTor) {
        if (withTor) {
            return httpClientWithTor;
        }
        else {
            return httpClientNoTor;
        }
    }

    /**
     * Create HTTP client instances
     *
     * @param isTorTurnedOn
     */
    public static void createHttpClientsInThread(final boolean isTorTurnedOn) {
        final boolean withTor = true;
        httpClientNoTor = createhOKHttpClient(!withTor);

        // Set up OkHttpClient with proxy in separate thread
        Thread networkThread = new Thread(() -> {
            httpClientWithTor = createhOKHttpClient(withTor);
        });

        // Start the thread
        networkThread.start();
        // Wait for the network thread to complete if tor should be on
        if (isTorTurnedOn) {
            try {
                networkThread.join();
            }
            catch (InterruptedException e) {
                e.printStackTrace(); // lazy dev initialization, but what gives
            }
        }
    }

    /**
     * Get existing or Init SOCKS proxy singleton
     *
     * @return Proxy
     */
    private static Proxy getTorProxy() {
        if (torProxy == null) {
            torProxy = new Proxy(Proxy.Type.SOCKS, new InetSocketAddress("localhost", 9050));
        }
        return torProxy;
    }

    /**
     * Create HTTP client instance. if {@code withTor} is true add Tor proxy to the configuration.
     *
     * @param withTor if true use SOCKS proxy for requests
     * @return OkHttpClient
     */
    private static OkHttpClient createhOKHttpClient(boolean withTor) {
        HttpLoggingInterceptor interceptor = new HttpLoggingInterceptor();
        interceptor.setLevel(HttpLoggingInterceptor.Level.BODY);

        return new OkHttpClient.Builder()
                .proxy(withTor ? getTorProxy() : null)
                .addInterceptor(interceptor)
                .connectTimeout(CONNECTION_TIMEOUT, TimeUnit.SECONDS)
                .readTimeout(READ_TIMEOUT, TimeUnit.SECONDS)
                .writeTimeout(WRITE_TIMEOUT, TimeUnit.SECONDS)
                .build();
    }

    private TorUtils() {
        // private
    }
}
