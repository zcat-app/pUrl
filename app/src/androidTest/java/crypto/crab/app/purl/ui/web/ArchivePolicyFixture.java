package crypto.crab.app.purl.ui.web;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.net.ssl.SSLSocket;
import okhttp3.OkHttpClient;
import okhttp3.tls.HandshakeCertificates;
import okhttp3.tls.HeldCertificate;

/** P-032 test-only TLS endpoint. Bounded connections, fixed synthetic responses, no relay. */
final class ArchivePolicyFixture implements Closeable {
    final byte[] certificate;
    final OkHttpClient client;
    final AtomicInteger connections = new AtomicInteger();
    final List<String> requests = Collections.synchronizedList(new ArrayList<>());
    final List<WireRequest> wireRequests = Collections.synchronizedList(new ArrayList<>());
    static final class WireRequest {
        final String method, path; final Map<String,String> headers; final byte[] body;
        WireRequest(String method, String path, Map<String,String> headers, byte[] body) {
            this.method = method;this.path = path;this.headers = headers;this.body = body;
        }
    }
    private final Map<String, Payload> pages = new ConcurrentHashMap<>();
    private final Set<Socket> sockets = ConcurrentHashMap.newKeySet();
    private final AtomicReference<Throwable> failure = new AtomicReference<>();
    private final ThreadPoolExecutor workers = new ThreadPoolExecutor(4, 4, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(16));
    private final ServerSocket server;
    private final Thread listener;
    private volatile boolean closed;

    private final TorRedirectTrace trace;

    ArchivePolicyFixture() throws Exception { this(null); }

    ArchivePolicyFixture(TorRedirectTrace trace) throws Exception {
        this.trace = trace;
        var cert = new HeldCertificate.Builder().commonName("127.0.0.1")
                .addSubjectAlternativeName("127.0.0.1").build();
        certificate = cert.certificate().getEncoded();
        var tls = new HandshakeCertificates.Builder().heldCertificate(cert).build();
        var trust = new HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate()).build();
        client = new OkHttpClient.Builder().proxy(java.net.Proxy.NO_PROXY)
                .sslSocketFactory(trust.sslSocketFactory(), trust.trustManager())
                .callTimeout(5, TimeUnit.SECONDS).followRedirects(false).build();
        server = tls.sslContext().getServerSocketFactory().createServerSocket(0, 16,
                InetAddress.getByName("127.0.0.1"));
        listener = new Thread(() -> {
            while (!closed) {
                try {
                    Socket socket = server.accept();
                    if (trace != null) trace.event("accepted peer=" + socket.getPort());
                    connections.incrementAndGet();
                    sockets.add(socket);
                    workers.execute(() -> {
                        try (socket) { serve((SSLSocket) socket); }
                        catch (Exception error) {
                            if (trace != null) trace.event("peer=" + socket.getPort() + " " + error.getClass().getSimpleName());
                            if (!closed) failure.compareAndSet(null, error);
                        } finally {
                            if (trace != null) trace.finished(socket.getPort());
                            sockets.remove(socket);
                        }
                    });
                } catch (Exception error) { if (!closed) failure.compareAndSet(null, error); }
            }
        }, "p032-tls-listener");
        listener.start();
    }
    String url(String path) { return "https://127.0.0.1:" + server.getLocalPort() + path; }
    boolean owns(String url) { return url != null && url.startsWith(url("/")); }
    void put(String path, String type, byte[] bytes) { pages.put(path, new Payload(type, bytes)); }
    void html(String path, String html) { put(path, "text/html; charset=UTF-8", html.getBytes(StandardCharsets.UTF_8)); }
    List<String> receipts() { synchronized (requests) { return new ArrayList<>(requests); } }
    void healthy() { if (failure.get() != null) throw new AssertionError("TLS fixture", failure.get()); }

    private void serve(SSLSocket socket) throws Exception {
        socket.setSoTimeout(4000);
        try { socket.startHandshake(); }
        catch (javax.net.ssl.SSLHandshakeException abandoned) {
            if (trace != null) trace.event("handshake abandoned peer=" + socket.getPort());
            return;
        }
        if (trace != null) trace.event("handshake complete peer=" + socket.getPort());
        final String first;
        try { first = line(socket.getInputStream()); }
        catch (java.net.SocketTimeoutException | java.net.SocketException abandoned) {
            if (trace != null) trace.event("peer=" + socket.getPort() + " " + abandoned.getClass().getSimpleName());
            return;
        }
        if (first == null && trace != null) trace.event("EOF without request peer=" + socket.getPort());
        if (first == null) return; // Chromium's speculative TLS connections carry no request.
        String[] parts = first.split(" ");
        if (parts.length != 3) throw new IOException("Invalid fixture request");
        Map<String,String> headers = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        String header;
        int count = 0, length = 0;
        while ((header = line(socket.getInputStream())) != null && !header.isEmpty()) {
            int colon = header.indexOf(':');
            if (colon <= 0) throw new IOException("Invalid header");
            headers.merge(header.substring(0, colon), header.substring(colon + 1).trim(), (a,b) -> a + "; " + b);
            if (++count > 64) throw new IOException("Too many headers");
            if (header.toLowerCase(java.util.Locale.ROOT).startsWith("content-length:"))
                length = Integer.parseInt(header.substring(15).trim());
        }
        if (length < 0 || length > 8192) throw new IOException("Body limit");
        byte[] body = new byte[length];
        for (int i = 0; i < length; i++) { int value = socket.getInputStream().read();
            if (value == -1) throw new IOException("Short body");body[i] = (byte)value; }
        wireRequests.add(new WireRequest(parts[0], parts[1], headers, body));
        if (trace != null) trace.request(socket.getPort(), parts[0], parts[1]);
        requests.add(parts[0] + " " + parts[1]);
        Payload payload = pages.get(parts[1]);
        int code = payload == null ? 404 : 200;
        if (payload == null) payload = new Payload("text/plain", new byte[0]);
        var out = socket.getOutputStream();
        out.write(("HTTP/1.1 " + code + " Fixture\r\nContent-Type: " + payload.type
                + "\r\nContent-Length: " + payload.bytes.length
                + "\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        out.write(payload.bytes); out.flush();
    }
    private static String line(InputStream input) throws IOException {
        var out = new ByteArrayOutputStream();
        for (int i = 0; i < 8192; i++) {
            int b = input.read();
            if (b == -1) return out.size() == 0 ? null : out.toString("US-ASCII");
            if (b == '\n') return out.toString("US-ASCII");
            if (b != '\r') out.write(b);
        }
        throw new IOException("Header line limit");
    }
    @Override public void close() throws IOException {
        closed = true; server.close();
        for (Socket socket : sockets) socket.close();
        workers.shutdownNow();
        client.connectionPool().evictAll(); client.dispatcher().executorService().shutdownNow();
        try {
            listener.join(5000);
            if (listener.isAlive() || !workers.awaitTermination(5, TimeUnit.SECONDS))
                throw new IOException("Fixture did not stop");
        } catch (InterruptedException error) { Thread.currentThread().interrupt(); throw new IOException(error); }
    }
    private static final class Payload {
        final String type; final byte[] bytes;
        Payload(String type, byte[] bytes) { this.type = type; this.bytes = bytes; }
    }
}
