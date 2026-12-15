package crypto.crab.app.purl.i2p;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import crypto.crab.app.purl.ui.web.NativeRouteBroker;
import okhttp3.*;
import okhttp3.tls.HandshakeCertificates;
import okhttp3.tls.HeldCertificate;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;

/** Owned numeric SOCKS/HTTP exchanges with controlled worker-table inputs tied to actual sockets.
 * Tests rebinding, not production worker observation or native Tor/I2P/readiness. */
public final class RedirectTimingFixture implements AutoCloseable {
    public static final String ORIGIN = "https://redirect-timing.purl.invalid";
    public static final String BODY = "<!doctype html><title>retained-timing-final</title><link rel='icon' href='data:,'><p>Original final bytes</p>";
    public final AtomicBoolean current = new AtomicBoolean(true);
    public final List<String> wire = Collections.synchronizedList(new ArrayList<>());
    public final List<I2pRequestTiming.Snapshot> hops = Collections.synchronizedList(new ArrayList<>());
    public final List<Connection> connections = Collections.synchronizedList(new ArrayList<>());
    public final List<Call> eventCalls = Collections.synchronizedList(new ArrayList<>());
    public final AtomicInteger accepted = new AtomicInteger();
    public final CountDownLatch releaseBody = new CountDownLatch(1);
    public final AtomicReference<Call> original = new AtomicReference<>();
    public final AtomicReference<I2pRequestTiming> timing = new AtomicReference<>();
    private final AtomicReference<Throwable> failure = new AtomicReference<>();
    private final List<Socket> sockets = Collections.synchronizedList(new ArrayList<>());
    private final SSLServerSocket server;
    private final NativeRouteBroker broker;
    private final Thread peer;
    public final OkHttpClient client;
    private volatile boolean closed, cancellationExpected;
    private final Object timingOwner = new Object();
    private final Source timingSource = new Source();

    public RedirectTimingFixture(boolean replace) throws Exception {
        this(replace, false);
    }

    public static RedirectTimingFixture forViewerReload(boolean replace) throws Exception {
        return new RedirectTimingFixture(replace, true);
    }

    private RedirectTimingFixture(boolean replace, boolean deferPeer) throws Exception {
        final var loopback = InetAddress.getByAddress(new byte[]{127,0,0,1});
        final var root = new HeldCertificate.Builder().commonName("Owned redirect timing CA").certificateAuthority(0).build();
        final var leaf = new HeldCertificate.Builder().commonName("Owned redirect timing leaf")
                .addSubjectAlternativeName("redirect-timing.purl.invalid").signedBy(root).build();
        final var serverTls = new HandshakeCertificates.Builder().heldCertificate(leaf,root.certificate()).build();
        final var clientTls = new HandshakeCertificates.Builder().addTrustedCertificate(root.certificate()).build();
        server = (SSLServerSocket)serverTls.sslContext().getServerSocketFactory().createServerSocket(0, 2, loopback);
        server.setSoTimeout(5000);
        broker = new NativeRouteBroker(true, current::get, (host, port, owner) -> {
            if (!host.equals("redirect-timing.purl.invalid") || port != 443) throw new IOException("Unexpected fixture destination");
            final var socket = new Socket();
            if (!owner.own(socket)) throw new IOException("Retired fixture connector");
            socket.connect(new InetSocketAddress(loopback, server.getLocalPort()), 2000);
            return socket;
        });
        
        client = new OkHttpClient.Builder().sslSocketFactory(clientTls.sslSocketFactory(),clientTls.trustManager()).proxy(new Proxy(Proxy.Type.SOCKS, broker.endpoint()))
                .dns(host -> { throw new UnknownHostException("Destination DNS refused"); })
                .retryOnConnectionFailure(false).protocols(List.of(Protocol.HTTP_1_1))
                .connectTimeout(3, TimeUnit.SECONDS).readTimeout(5, TimeUnit.SECONDS)
                .eventListenerFactory(call -> {
                    if (!original.compareAndSet(null, call)) throw new AssertionError("Final handoff refetched");
                    var observed = call.request().tag(I2pRequestTiming.class);
                    if (observed == null) observed = new I2pRequestTiming(timingOwner, timingSource);
                    timing.set(observed);
                    final var delegate = observed.listenerFor(timingOwner, call);
                    return new okhttp3.EventListener() {
                        public void connectionAcquired(Call actual, Connection connection) {
                            eventCalls.add(actual); connections.add(connection); timingSource.acquired(connection); delegate.connectionAcquired(actual, connection);
                        }
                        public void connectionReleased(Call actual, Connection connection) {
                            eventCalls.add(actual); delegate.connectionReleased(actual, connection);
                        }
                        public void callEnd(Call actual) { eventCalls.add(actual); delegate.callEnd(actual); }
                        public void callFailed(Call actual, IOException error) { eventCalls.add(actual); delegate.callFailed(actual,error); }
                    };
                }).addNetworkInterceptor(chain -> {
                    if (chain.call() != original.get()) throw new AssertionError("Redirect changed original Call");
                    hops.add(connection());
                    return chain.proceed(chain.request());
                }).build();
        peer = new Thread(() -> {
            try {
                Socket socket = accept();
                final String first = headers(socket);
                if (!first.startsWith("GET /start ")) throw new IOException("Initial request mismatch: " + first);
                wire.add("/start");
                socket.getOutputStream().write(("HTTP/1.1 302 Found\r\nLocation: " + ORIGIN + "/final\r\nContent-Length: 1\r\nConnection: "
                        + (replace ? "close" : "keep-alive") + "\r\n\r\nx").getBytes(StandardCharsets.US_ASCII));
                socket.getOutputStream().flush();
                if (replace) { socket.close(); socket = accept(); }
                final String second = headers(socket);
                if (!second.startsWith("GET /final ")) throw new IOException("Final request mismatch: " + second);
                wire.add("/final");
                final byte[] bytes = BODY.getBytes(StandardCharsets.UTF_8);
                socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=UTF-8\r\nCache-Control: no-store\r\nContent-Length: "
                        + bytes.length + "\r\nConnection: keep-alive\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                socket.getOutputStream().flush();
                if (!releaseBody.await(5, TimeUnit.SECONDS)) throw new IOException("Final body release deadline");
                socket.getOutputStream().write(bytes); socket.getOutputStream().flush();
                while (socket.getInputStream().read() != -1) { throw new IOException("Unexpected final refetch bytes"); }
            } catch (Throwable error) {
                if (!closed && !(cancellationExpected && (error instanceof EOFException || error instanceof SocketException)))
                    failure.compareAndSet(null,error);
            }
        }, "p053-redirect-timing-peer");
        if (!deferPeer) startPeer();
    }

    /** Start the original bounded accept once the viewer is ready for its explicit reload. */
    public void startPeer() { peer.start(); }

    private Socket accept() throws IOException {
        final var socket = (SSLSocket)server.accept(); socket.setSoTimeout(8000); sockets.add(socket); accepted.incrementAndGet(); socket.startHandshake(); return socket;
    }
    public Request request() {
        final var observed = new I2pRequestTiming(timingOwner,timingSource);
        return new Request.Builder().url(ORIGIN + "/start").tag(I2pRequestTiming.class,observed).build();
    }
    public void expectCancellation() { cancellationExpected = true; }
    public I2pRequestTiming.Snapshot connection() throws IOException {
        final long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        do {
            final var observed = timing.get().snapshot();
            if (observed.kind == I2pRequestTiming.Kind.CONNECTION) return observed;
            try { Thread.sleep(2); } catch (InterruptedException error) { Thread.currentThread().interrupt(); throw new IOException(error); }
        } while (System.nanoTime() < until);
        throw new IOException("Current redirect connection timing unavailable: " + timing.get().snapshot().kind);
    }
    public void verify(boolean replace) {
        if (!wire.equals(List.of("/start", "/final")) || accepted.get() != (replace ? 2 : 1) || hops.size() != 2)
            throw new AssertionError("Unexpected wire/connection/hop counts: " + wire + "/" + accepted + "/" + hops.size());
        if (connections.size() != (replace ? 2 : 1) || replace && connections.get(0) == connections.get(1))
            throw new AssertionError("Actual connection replacement/reuse mismatch");
        if ((hops.get(0).incarnation == hops.get(1).incarnation) == replace)
            throw new AssertionError("Countdown retained an earlier connection incarnation");
        for (final var call : eventCalls) if (call != original.get()) throw new AssertionError("Timing event changed Call");
        if (failure.get() != null) throw new AssertionError("Owned peer failed",failure.get());
    }
    private final class Source implements I2pRequestTiming.Source {
        private final Map<Connection,long[]> rows = new IdentityHashMap<>();
        private long incarnation;
        synchronized void acquired(Connection connection) {
            rows.computeIfAbsent(connection, ignored -> new long[]{++incarnation, nowMs()});
        }
        public boolean current() { return current.get(); }
        public InetSocketAddress endpoint() { return broker.endpoint(); }
        public long nowMs() { return TimeUnit.NANOSECONDS.toMillis(System.nanoTime()); }
        public long sessionRemainingMs() { return 600000; }
        public synchronized I2pConnectionTimes times() {
            final long at = nowMs();
            final var live = rows.entrySet().stream().filter(e -> !e.getKey().socket().isClosed()).toList();
            final var ports = new int[live.size()]; final var ids = new long[live.size()];
            final var idle = new long[live.size()]; final var active = new long[live.size()];
            for (int i=0;i<live.size();i++) {
                final var row=live.get(i); ports[i]=row.getKey().socket().getLocalPort(); ids[i]=row.getValue()[0];
                final long elapsed=at-row.getValue()[1];
                // Distinct finite allowances make a stale earlier-hop binding observable.
                idle[i]=Math.max(0,60000-ids[i]*5000-elapsed);
                active[i]=Math.max(0,900000-ids[i]*10000-elapsed);
            }
            return I2pConnectionTimes.decode(at,ports,ids,idle,active,nowMs());
        }
    }
    public void close() throws Exception {
        releaseBody.countDown();
        if (original.get() != null) original.get().cancel();
        client.connectionPool().evictAll(); client.dispatcher().executorService().shutdownNow();
        broker.close(); final boolean stopped = broker.awaitStopped(3000);
        peer.join(3000);
        closed = true; server.close(); for (final var socket : sockets) socket.close();
        peer.join(2000);
        if (timing.get() != null) timing.get().close();
        if (!stopped || peer.isAlive()) throw new AssertionError("Original redirect actors did not retire");
        if (failure.get() != null) throw new AssertionError("Owned peer failed",failure.get());
    }
    private static String headers(Socket socket) throws IOException {
        final var out = new ByteArrayOutputStream(); int matched=0;
        for (int count=0;count<8192;count++) {
            int b=socket.getInputStream().read(); if (b<0) throw new EOFException(); out.write(b);
            matched = b == (matched==0 || matched==2 ? '\r' : '\n') ? matched+1 : b=='\r' ? 1 : 0;
            if (matched==4) return new String(out.toByteArray(),StandardCharsets.US_ASCII);
        }
        throw new IOException("Owned redirect headers exceeded bound");
    }
}
