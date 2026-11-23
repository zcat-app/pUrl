package crypto.crab.app.purl.nym;

import crypto.crab.app.purl.ui.web.NativeRouteConnector.NymResolver;
import crypto.crab.app.purl.ui.web.NativeRouteConnector.ResolvedAddresses;
import crypto.crab.app.purl.ui.web.NativeRouteConnector.ResolverSocket;
import crypto.crab.app.purl.utils.NymDestinationPolicy;

import java.io.IOException;
import java.net.ProtocolException;
import java.net.Proxy;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.CacheControl;
import okhttp3.ConnectionPool;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import org.xbill.DNS.Name;
import org.xbill.DNS.Type;

/** DNS over HTTPS over sockets owned by one managed Nym broker acquisition. */
final class NymDohResolver implements NymResolver {
    private static final MediaType DNS_MESSAGE = MediaType.get("application/dns-message");
    private static final int MAX_MESSAGE_BYTES = 65535;
    private static final int MAX_ALIAS_HOPS = 16;

    private final HttpUrl endpoint;
    private final OkHttpClient transport;

    NymDohResolver(HttpUrl endpoint) {
        this(endpoint, new OkHttpClient.Builder());
    }

    NymDohResolver(HttpUrl endpoint, OkHttpClient.Builder builder) {
        if (endpoint == null || !endpoint.isHttps() || !endpoint.username().isEmpty()
                || !endpoint.password().isEmpty() || !NymDestinationPolicy.permitsHost(endpoint.host(), endpoint.port())) {
            throw new IllegalArgumentException("Invalid Nym resolver endpoint");
        }
        this.endpoint = endpoint;
        this.transport = builder.proxy(Proxy.NO_PROXY)
                .followRedirects(false).followSslRedirects(false)
                .retryOnConnectionFailure(false).fastFallback(false)
                .addNetworkInterceptor(chain -> {
                    final var response = chain.proceed(chain.request());
                    // Reject HTTP failures before OkHttp can replay a DNS POST after a 503.
                    if (response.code() == 200) return response;
                    response.close();
                    throw new ProtocolException("Invalid Nym DNS HTTP response");
                })
                .cache(null).build();
    }

    @Override public ResolvedAddresses resolve(String canonicalHost, ResolverSocket socket, long deadline)
            throws IOException {
        if (!NymDestinationPolicy.permitsHost(canonicalHost, 443)) {
            throw new ProtocolException("Invalid Nym DNS name");
        }
        final var pool = new ConnectionPool();
        final var client = transport.newBuilder().connectionPool(pool).socketFactory(socket)
                .dns(name -> {
                    if (!endpoint.host().equals(name)) throw new UnknownHostException("Unexpected resolver name");
                    return List.of(socket.bootstrapAddress());
                }).build();
        try {
            final var original = Name.fromString(canonicalHost + ".");
            final var v4 = lookup(client, original, Type.A, deadline);
            final var v6 = lookup(client, original, Type.AAAA, deadline);
            final var addresses = new ArrayList<>(v4.addresses());
            addresses.addAll(v6.addresses());
            return new ResolvedAddresses(canonicalHost, addresses,
                    earlier(v4.expiryNanos(), v6.expiryNanos()));
        } finally {
            // Release the original owned resolver socket before the broker dials the destination.
            pool.evictAll();
        }
    }

    private NymDnsMessage.Answer lookup(OkHttpClient client, Name original, int type, long deadline) throws IOException {
        final var visited = new HashSet<Name>();
        long expiry = deadline;
        Name target = original;
        while (visited.size() <= MAX_ALIAS_HOPS && !visited.contains(target)) {
            if (!NymDestinationPolicy.permitsHost(target.toString(true), 443)) {
                throw new ProtocolException("Nym DNS alias refused");
            }
            final var query = NymDnsMessage.query(target, type);
            final var request = new Request.Builder().url(endpoint)
                    .header("Accept", DNS_MESSAGE.toString()).cacheControl(CacheControl.FORCE_NETWORK)
                    .post(RequestBody.create(query.toWire(), DNS_MESSAGE)).build();
            final long started = System.nanoTime();
            final long remaining = deadline - started;
            if (remaining <= 0) throw new SocketTimeoutException("Nym DNS deadline");
            final var call = client.newCall(request);
            call.timeout().timeout(remaining, TimeUnit.NANOSECONDS);
            try (var response = call.execute()) {
                final var body = response.body();
                final var contentType = body.contentType();
                if (contentType == null || !DNS_MESSAGE.type().equals(contentType.type())
                        || !DNS_MESSAGE.subtype().equals(contentType.subtype())
                        || body.contentLength() > MAX_MESSAGE_BYTES || body.source().request(MAX_MESSAGE_BYTES + 1L)) {
                    throw new ProtocolException("Invalid Nym DNS HTTP response");
                }
                final var answer = NymDnsMessage.parse(query, body.source().readByteArray(),
                        response.headers("Age"), started, deadline, visited, MAX_ALIAS_HOPS);
                expiry = earlier(expiry, answer.expiryNanos());
                if (answer.follow() == null) return new NymDnsMessage.Answer(answer.addresses(), expiry, null);
                target = answer.follow();
            }
        }
        throw new ProtocolException("Nym DNS alias chain refused");
    }

    static long earlier(long one, long other) {
        final long now = System.nanoTime();
        return one - now < other - now ? one : other;
    }
}
