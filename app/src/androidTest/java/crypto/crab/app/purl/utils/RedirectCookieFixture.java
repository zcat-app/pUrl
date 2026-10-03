package crypto.crab.app.purl.utils;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.function.BooleanSupplier;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.net.ssl.SSLSocket;

import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.tls.HandshakeCertificates;
import okhttp3.tls.HeldCertificate;

/** Bounded synthetic TLS destinations with separate direct and SOCKS receipts. */
final class RedirectCookieFixture implements Closeable {
    static final String A = "a.redirect-cookie.purl.invalid";
    static final String B = "b.redirect-cookie.purl.invalid";
    static final String CHILD = "child." + A;
    private static final Set<String> HOSTS = Set.of(A, B, CHILD);
    final HandshakeCertificates trust;
    private final ServerSocket directTls;
    private final ServerSocket proxiedTls;
    private final ServerSocket alternateTls;
    private final ServerSocket proxiedAlternateTls;
    private final ServerSocket socks;
    private final ThreadPoolExecutor httpWorkers = pool();
    private final ThreadPoolExecutor proxyWorkers = pool();
    private final ThreadPoolExecutor relayWorkers = pool();
    private final List<Thread> listeners = new ArrayList<>();
    private final Set<Socket> sockets = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final List<Receipt> receipts = Collections.synchronizedList(new ArrayList<>());
    private final Map<String, Reply> routes = new ConcurrentHashMap<>();
    private final Map<String, ResponseGate> responseGates = new ConcurrentHashMap<>();
    private final List<OkHttpClient> clients = new ArrayList<>();
    private final AtomicReference<Throwable> failure = new AtomicReference<>();
    final AtomicInteger directConnections = new AtomicInteger();
    private volatile boolean closed;

    RedirectCookieFixture() throws Exception {
        final var certificate = new HeldCertificate.Builder().commonName(A)
                .addSubjectAlternativeName(A).addSubjectAlternativeName(B)
                .addSubjectAlternativeName(CHILD).build();
        final var tls = new HandshakeCertificates.Builder().heldCertificate(certificate).build();
        trust = new HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate()).build();
        final var loopback = InetAddress.getByName("127.0.0.1");
        directTls = tls.sslContext().getServerSocketFactory().createServerSocket(0, 8, loopback);
        proxiedTls = tls.sslContext().getServerSocketFactory().createServerSocket(0, 8, loopback);
        alternateTls = tls.sslContext().getServerSocketFactory().createServerSocket(0, 8, loopback);
        proxiedAlternateTls = tls.sslContext().getServerSocketFactory().createServerSocket(0, 8, loopback);
        socks = new ServerSocket(0, 8, loopback);
        listen(directTls, httpWorkers, socket -> serve(socket, false));
        listen(proxiedTls, httpWorkers, socket -> serve(socket, true));
        listen(alternateTls, httpWorkers, socket -> serve(socket, false));
        listen(proxiedAlternateTls, httpWorkers, socket -> serve(socket, true));
        listen(socks, proxyWorkers, this::relaySocks);
    }

    String url(final String host, final String path) { return "https://" + host + ":" + directTls.getLocalPort() + path; }
    String alternateUrl(final String host, final String path) { return "https://" + host + ":" + alternateTls.getLocalPort() + path; }
    InetSocketAddress proxy() { return new InetSocketAddress("127.0.0.1", socks.getLocalPort()); }

    OkHttpClient client(final boolean withProxy) {
        return configure(withProxy ? TorUtils.createTorClient(proxy()) : TorUtils.getHttpClient(false));
    }
    OkHttpClient configure(final OkHttpClient selected) {
        final var client = selected.newBuilder().sslSocketFactory(trust.sslSocketFactory(), trust.trustManager())
                .dispatcher(new okhttp3.Dispatcher()).connectionPool(new okhttp3.ConnectionPool())
                .protocols(List.of(Protocol.HTTP_1_1))
                .dns(host -> {
                    if (!HOSTS.contains(host)) throw new java.net.UnknownHostException("Outside fixture");
                    return List.of(InetAddress.getByName("127.0.0.1"));
                }).callTimeout(8, TimeUnit.SECONDS).build();
        clients.add(client);
        return client;
    }

    ResponseGate holdResponse(final String host, final String path, final BooleanSupplier canceled) {
        final var gate = new ResponseGate(canceled);
        responseGates.put(host + path, gate);
        return gate;
    }
    void redirect(final String host, final String path, final int code, final String target) {
        routes.put(host + path, new Reply(code, "Location: " + target + "\r\n", ""));
    }
    void redirectOnce(final String host, final String path, final String target) {
        final var reply = new Reply(302, "Location: " + target + "\r\n", "");
        reply.once = true;
        routes.put(host + path, reply);
    }
    void reply(final String host, final String path, final int code, final String headers, final String body) {
        routes.put(host + path, new Reply(code, headers, body));
    }
    void replyBytes(final String host, final String path, final int code, final String headers,
                    final byte[] body, final boolean chunked) {
        routes.put(host + path, new Reply(code, headers, body, chunked));
    }
    void page(final String host, final String path, final String html) {
        routes.put(host + path, new Reply(200, "", html));
    }
    void pageRequiringCookie(final String host, final String path, final String cookie, final String html) {
        final var reply = new Reply(200, "", html);
        reply.requiredCookie = cookie;
        routes.put(host + path, reply);
    }
    List<Receipt> receipts() { synchronized (receipts) { return new ArrayList<>(receipts); } }
    void assertHealthy() {
        if (failure.get() != null) throw new AssertionError("Cookie fixture failure; synthetic receipts=" + receipts(), failure.get());
    }

    private void serve(final Socket socket, final boolean proxied) throws Exception {
        if (!proxied) directConnections.incrementAndGet();
        if (socket instanceof SSLSocket) ((SSLSocket) socket).startHandshake();
        final var in = socket.getInputStream();
        final var first = line(in);
        if (first == null) return;
        final var parts = first.split(" ");
        if (parts.length != 3) throw new IOException("Malformed fixture request");
        final var headers = new java.util.HashMap<String, String>();
        String line;
        while ((line = line(in)) != null && !line.isEmpty()) {
            final int colon = line.indexOf(':');
            if (colon < 1) throw new IOException("Malformed fixture header");
            headers.merge(line.substring(0, colon).toLowerCase(Locale.ROOT),
                    line.substring(colon + 1).trim(), (a, b) -> a + "; " + b);
        }
        final var host = headers.getOrDefault("host", "").split(":")[0];
        if (!HOSTS.contains(host)) throw new IOException("Outside fixture host");
        final int length = Integer.parseInt(headers.getOrDefault("content-length", "0"));
        if (length < 0 || length > 16384 || headers.containsKey("transfer-encoding")) {
            throw new IOException("Unsupported fixture body");
        }
        final var body = new String(bytes(in, length), StandardCharsets.UTF_8);
        receipts.add(new Receipt(host, parts[1], parts[0], headers.get("cookie"), body, proxied, headers));
        // Chromium may request a favicon for the temporary/error documents. It is a
        // distinct observed request, with no synthetic body to race an icon cancellation.
        var reply = routes.getOrDefault(host + parts[1], "/favicon.ico".equals(parts[1])
                ? new Reply(204, "", "") : new Reply(200, "", "OK"));
        if (reply.once) routes.remove(host + parts[1], reply);
        if (reply.requiredCookie != null && !java.util.Arrays.asList(
                headers.getOrDefault("cookie", "").split(";\\s*")).contains(reply.requiredCookie)) {
            reply = new Reply(401, "", "<html><head><title>session-missing</title></head></html>");
        }
        final var gate = responseGates.get(host + parts[1]);
        if (gate != null) {
            gate.entered.countDown();
            if (!gate.release.await(15, TimeUnit.SECONDS)) throw new IOException("Synthetic response gate timed out");
            // Skip only a reply whose captured Call is positively observed as canceled.
            // No arbitrary IO errors are suppressed; the test requires cancellation.
            if (gate.canceled.getAsBoolean()) {
                gate.skippedCanceledReply = true;
                gate.finished.countDown();
                return;
            }
        }
        final var payload = reply.body;
        final var out = socket.getOutputStream();
        final boolean explicitType = ("\r\n" + reply.headers).toLowerCase(Locale.ROOT).contains("\r\ncontent-type:");
        final String framing = reply.code == 204 ? "" : reply.chunked ? "Transfer-Encoding: chunked\r\n" : "Content-Length: " + payload.length + "\r\n";
        try {
            out.write(("HTTP/1.1 " + reply.code + " Fixture\r\n"
                    + (explicitType || reply.code == 204 ? "" : "Content-Type: text/html; charset=UTF-8\r\n")
                    + framing + "Cache-Control: no-store\r\nConnection: close\r\n"
                    + reply.headers + "\r\n").getBytes(StandardCharsets.US_ASCII));
            if (!"HEAD".equals(parts[0]) && reply.code != 204) {
                if (reply.chunked) {
                    // Nonempty chunks exercise actual HTTP framing and split text byte sequences.
                    final int split = Math.max(1, payload.length / 2);
                    for (int offset = 0; offset < payload.length; offset += split) {
                        final int count = Math.min(split, payload.length - offset);
                        out.write((Integer.toHexString(count) + "\r\n").getBytes(StandardCharsets.US_ASCII));
                        out.write(payload, offset, count);
                        out.write("\r\n".getBytes(StandardCharsets.US_ASCII));
                    }
                    out.write("0\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                } else out.write(payload);
            }
            out.flush();
        } catch (IOException error) {
            throw new IOException("Synthetic fixture response write failed for " + parts[0] + " "
                    + host + parts[1] + " (status " + reply.code + ", chunked " + reply.chunked + ")", error);
        } finally {
            if (gate != null) gate.finished.countDown();
        }
    }

    private void relaySocks(final Socket client) throws Exception {
        final var in = client.getInputStream();
        final var out = client.getOutputStream();
        if (read(in) != 5) throw new IOException("Invalid SOCKS version");
        final int methods = read(in);
        boolean noAuth = false;
        for (int i = 0; i < methods; i++) noAuth |= read(in) == 0;
        if (!noAuth) throw new IOException("Unsupported SOCKS auth");
        out.write(new byte[]{5, 0}); out.flush();
        if (read(in) != 5 || read(in) != 1 || read(in) != 0 || read(in) != 3) {
            throw new IOException("Expected SOCKS domain request");
        }
        final var host = new String(bytes(in, read(in)), StandardCharsets.US_ASCII);
        final int port = read(in) * 256 + read(in);
        if (!HOSTS.contains(host) || (port != directTls.getLocalPort() && port != alternateTls.getLocalPort())) {
            throw new IOException("Outside fixture SOCKS destination");
        }
        try (final var upstream = new Socket()) {
            sockets.add(upstream);
            upstream.connect(new InetSocketAddress("127.0.0.1", port == directTls.getLocalPort()
                    ? proxiedTls.getLocalPort() : proxiedAlternateTls.getLocalPort()), 2000);
            upstream.setSoTimeout(4000);
            out.write(new byte[]{5, 0, 0, 1, 127, 0, 0, 1, 0, 0}); out.flush();
            final var back = relayWorkers.submit(() -> {
                try { copy(upstream.getInputStream(), out); }
                catch (IOException ignored) { }
                finally { try { client.shutdownOutput(); } catch (IOException ignored) { } }
            });
            try { copy(in, upstream.getOutputStream()); }
            catch (IOException ignored) { /* Either peer may close after the final HTTP response. */ }
            finally {
                try { upstream.shutdownOutput(); } catch (IOException ignored) { }
                try { back.get(4500, TimeUnit.MILLISECONDS); }
                catch (Exception error) { back.cancel(true); }
                sockets.remove(upstream);
            }
        }
    }

    private static ThreadPoolExecutor pool() {
        return new ThreadPoolExecutor(4, 4, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(16), task -> {
            final var thread = new Thread(task, "purl-cookie-fixture-worker");
            thread.setDaemon(true);
            return thread;
        });
    }
    private interface Handler { void run(Socket socket) throws Exception; }
    private void listen(final ServerSocket server, final ThreadPoolExecutor workers, final Handler handler) {
        final var thread = new Thread(() -> {
            while (!closed) {
                try {
                    final var socket = server.accept();
                    socket.setSoTimeout(4000);
                    sockets.add(socket);
                    try {
                        workers.execute(() -> {
                            try (socket) { handler.run(socket); }
                            catch (Exception error) { if (!closed) failure.compareAndSet(null, error); }
                            finally { sockets.remove(socket); }
                        });
                    } catch (RuntimeException error) {
                        sockets.remove(socket); socket.close(); throw error;
                    }
                } catch (Exception error) { if (!closed) failure.compareAndSet(null, error); }
            }
        }, "purl-cookie-fixture-listener");
        thread.setDaemon(true);
        listeners.add(thread);
        thread.start();
    }
    private static int read(final InputStream in) throws IOException {
        final int value = in.read();
        if (value < 0) throw new IOException("Unexpected fixture EOF");
        return value;
    }
    private static byte[] bytes(final InputStream in, final int length) throws IOException {
        final var result = new byte[length];
        for (int i = 0; i < length; i++) result[i] = (byte) read(in);
        return result;
    }
    private static String line(final InputStream in) throws IOException {
        final var result = new ByteArrayOutputStream();
        for (int size = 0; size < 16384; size++) {
            final int value = in.read();
            if (value < 0) return result.size() == 0 ? null : result.toString("US-ASCII");
            if (value == '\n') return result.toString("US-ASCII").replace("\r", "");
            result.write(value);
        }
        throw new IOException("Oversized fixture line");
    }
    private static void copy(final InputStream in, final OutputStream out) throws IOException {
        final var buffer = new byte[4096];
        int count;
        while ((count = in.read(buffer)) >= 0) { out.write(buffer, 0, count); out.flush(); }
    }
    @Override public void close() throws IOException {
        closed = true;
        for (final var gate : responseGates.values()) gate.release.countDown();
        for (final var client : clients) {
            client.dispatcher().cancelAll();
            client.connectionPool().evictAll();
            client.dispatcher().executorService().shutdownNow();
        }
        for (final var server : List.of(directTls, proxiedTls, alternateTls, proxiedAlternateTls, socks)) server.close();
        for (final var socket : sockets) try { socket.close(); } catch (IOException ignored) { }
        for (final var pool : List.of(httpWorkers, proxyWorkers, relayWorkers)) pool.shutdownNow();
        try {
            for (final var thread : listeners) thread.join(1000);
            for (final var pool : List.of(httpWorkers, proxyWorkers, relayWorkers)) pool.awaitTermination(1, TimeUnit.SECONDS);
        } catch (InterruptedException error) { Thread.currentThread().interrupt(); }
    }
    static final class ResponseGate {
        final CountDownLatch entered = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final CountDownLatch finished = new CountDownLatch(1);
        private final BooleanSupplier canceled;
        volatile boolean skippedCanceledReply;
        ResponseGate(final BooleanSupplier canceled) { this.canceled = canceled; }
    }
    static final class Receipt {
        final String host, path, method, cookie, body;
        final boolean proxied;
        final Map<String, String> headers;
        Receipt(String host, String path, String method, String cookie, String body, boolean proxied,
                Map<String, String> headers) {
            this.host = host; this.path = path; this.method = method; this.cookie = cookie;
            this.body = body; this.proxied = proxied;
            this.headers = Map.copyOf(headers);
        }
        @Override public String toString() {
            return method + " " + host + path + (proxied ? " [SOCKS]" : " [direct]");
        }
    }
    private static final class Reply {
        final int code;
        final String headers;
        final byte[] body;
        final boolean chunked;
        boolean once;
        String requiredCookie;
        Reply(int code, String headers, String body) {
            this(code, headers, body.getBytes(StandardCharsets.UTF_8), false);
        }
        Reply(int code, String headers, byte[] body, boolean chunked) {
            this.code = code; this.headers = headers; this.body = body.clone(); this.chunked = chunked;
        }
    }
}
