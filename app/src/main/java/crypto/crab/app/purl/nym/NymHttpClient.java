package crypto.crab.app.purl.nym;

import crypto.crab.app.purl.ui.web.NativeRouteBroker;
import crypto.crab.app.purl.utils.NymDestinationPolicy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.UnknownHostException;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;

/** HTTP adapter for the worker broker shared with WebView. */
final class NymHttpClient {
    static OkHttpClient create(InetSocketAddress broker, BooleanSupplier current) {
        if (broker == null || broker.isUnresolved() || !broker.getAddress().isLoopbackAddress()
                || broker.getPort() == 0) throw new IllegalArgumentException("Nym broker unavailable");
        return new OkHttpClient.Builder()
                .proxy(new Proxy(Proxy.Type.SOCKS, broker))
                .dns(host -> { throw new UnknownHostException("Nym requires remote destination resolution"); })
                .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
                .callTimeout(NativeRouteBroker.NYM_CONNECTION_LIFETIME_MS, TimeUnit.MILLISECONDS)
                .connectTimeout(20, TimeUnit.SECONDS).readTimeout(45, TimeUnit.SECONDS)
                .writeTimeout(45, TimeUnit.SECONDS)
                .addInterceptor(chain -> {
                    if (!current.getAsBoolean() || !permitsRequest(chain.request()))
                        throw new IOException("Nym request refused");
                    return chain.proceed(chain.request());
                }).build();
    }

    private static boolean permitsRequest(Request request) {
        if (NymDestinationPolicy.permitsUrl(request.url().toString())) return true;
        final var initial = request.tag(NymDestinationPolicy.CredentialLink.class);
        return initial != null && "GET".equals(request.method())
                && request.url().equals(HttpUrl.parse(initial.original()));
    }

    private NymHttpClient() { }
}
