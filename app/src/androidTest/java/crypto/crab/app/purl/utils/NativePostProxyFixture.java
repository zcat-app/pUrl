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
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.net.ssl.SSLSocket;

import okhttp3.tls.HandshakeCertificates;
import okhttp3.tls.HeldCertificate;

/** Two loopback-port origins, with separate TLS collectors behind bounded SOCKS. No public traffic. */
final class NativePostProxyFixture implements Closeable {
    static final String BODY = "value=caf%C3%A9+%26+%C5%BE&dup=one&dup=two";
    final byte[] certificate;
    final AtomicInteger directConnections = new AtomicInteger();
    final AtomicInteger proxyConnections = new AtomicInteger();
    final AtomicInteger socksConnections = new AtomicInteger();
    final AtomicInteger preHttpAbandoned = new AtomicInteger();
    final AtomicInteger rejectedDestinations = new AtomicInteger();
    final AtomicInteger relayPeerClosures = new AtomicInteger();
    final AtomicInteger socksHandshakeAbandoned = new AtomicInteger();
    private final ServerSocket[] direct = new ServerSocket[2], proxied = new ServerSocket[2];
    private final ServerSocket socks;
    private final ThreadPoolExecutor httpWorkers = pool(), socksWorkers = pool(), relayWorkers = pool();
    private final Set<Socket> sockets = ConcurrentHashMap.newKeySet();
    private final Set<Socket> socksClients = ConcurrentHashMap.newKeySet();
    private final List<Thread> listeners = new ArrayList<>();
    private final List<Receipt> receipts = Collections.synchronizedList(new ArrayList<>());
    private final AtomicReference<Throwable> failure = new AtomicReference<>();
    private final String cookiePrefix = "p026native" + Long.toHexString(System.nanoTime());
    private volatile boolean closed;
    private volatile boolean proxyStopped;

    NativePostProxyFixture() throws Exception {
        final var cert = new HeldCertificate.Builder().commonName("127.0.0.1").addSubjectAlternativeName("127.0.0.1").build();
        certificate = cert.certificate().getEncoded();
        final var tls = new HandshakeCertificates.Builder().heldCertificate(cert).build();
        final var loopback = InetAddress.getByName("127.0.0.1");
        for (int i = 0; i < 2; i++) {
            direct[i] = tls.sslContext().getServerSocketFactory().createServerSocket(0, 8, loopback);
            proxied[i] = tls.sslContext().getServerSocketFactory().createServerSocket(0, 8, loopback);
            final int origin = i;
            listen(direct[i], httpWorkers, directConnections, socket -> serve(socket, origin, false));
            listen(proxied[i], httpWorkers, proxyConnections, socket -> serve(socket, origin, true));
        }
        socks = new ServerSocket(0, 8, loopback);
        listen(socks, socksWorkers, socksConnections, this::relaySocks);
    }

    String url(final int origin, final String path) { return "https://127.0.0.1:" + direct[origin].getLocalPort() + path; }
    int proxyPort() { return socks.getLocalPort(); }
    void stopProxy() throws IOException {
        proxyStopped = true;
        socks.close();
        for (final var socket : socksClients) socket.close();
    }
    String seedCookie() { return cookiePrefix + "seed"; }
    String redirectCookie() { return cookiePrefix + "redirect"; }
    String destinationCookie() { return cookiePrefix + "destination"; }
    boolean containsUrl(final String url) {
        return url != null && (url.startsWith(this.url(0, "/")) || url.startsWith(this.url(1, "/")));
    }
    List<Receipt> receipts() { synchronized (receipts) { return new ArrayList<>(receipts); } }
    void assertHealthy() {
        if (failure.get() != null) throw new AssertionError("Native POST local fixture failed", failure.get());
        if (rejectedDestinations.get() != 0) throw new AssertionError("SOCKS attempted a destination outside the local fixture");
    }

    private void serve(final Socket socket, final int origin, final boolean viaProxy) throws Exception {
        try { ((SSLSocket) socket).startHandshake(); }
        catch (javax.net.ssl.SSLHandshakeException error) {
            // Chromium can abandon its first self-signed handshake before the pinned
            // onReceivedSslError decision retries it. No HTTP bytes were accepted here.
            preHttpAbandoned.incrementAndGet(); return;
        }
        final var in = socket.getInputStream();
        final String first;
        try { first = line(in); }
        catch (java.net.SocketTimeoutException | java.net.SocketException abandoned) {
            // Limited to pre-request speculative connections. Header/body/response IO
            // failures below remain fatal and exact completed receipts are mandatory.
            preHttpAbandoned.incrementAndGet(); return;
        }
        if (first == null) { preHttpAbandoned.incrementAndGet(); return; }
        final String[] request = first.split(" ");
        if (request.length != 3) throw new IOException("Malformed request");
        final var headers = new HashMap<String, String>();
        String header;
        while ((header = line(in)) != null && !header.isEmpty()) {
            final int colon = header.indexOf(':');
            if (colon < 1) throw new IOException("Malformed header");
            headers.merge(header.substring(0, colon).toLowerCase(Locale.ROOT), header.substring(colon + 1).trim(), (a, b) -> a + "; " + b);
        }
        final int length = Integer.parseInt(headers.getOrDefault("content-length", "0"));
        if (length < 0 || length > 16384 || headers.containsKey("transfer-encoding")) throw new IOException("Unsupported body framing");
        final byte[] body = bytes(in, length);
        receipts.add(new Receipt(origin, viaProxy, request[0], request[1], headers, body));
        int status = 200;
        String extra = "", payload;
        switch (request[1]) {
            case "/pause-a":
            case "/inflight-a":
                payload = html(request[1].substring(1), "A");
                break;
            case "/inflight-b":
                payload = html(request[1].substring(1), "<button onclick=\"document.title='b-clicked'\" "
                        + "style='display:block;width:100%;height:4000px'>B</button>");
                break;
            case "/form":
            case "/form-cross":
            case "/form-frame":
                final String action = request[1].equals("/form-cross") ? "/post-cross" : "/post";
                extra = "Set-Cookie: " + seedCookie() + "=ready; Path=/; Secure; HttpOnly; SameSite=Lax\r\n";
                payload = html("native-form-ready", "<form method='post' "
                        + (request[1].equals("/form-frame") ? "target='form_target' " : "") + "action='" + action + "'>"
                        + "<input type='hidden' name='value' value='café &amp; ž'><input type='hidden' name='dup' value='one'>"
                        + "<input type='hidden' name='dup' value='two'><button style='display:block;width:100%;height:220px'>Submit native form</button></form>"
                        + (request[1].equals("/form-frame") ? "<iframe name='form_target' style='width:100%;height:180px'></iframe>" : ""));
                break;
            case "/post":
            case "/post-cross":
                status = 303;
                extra = "Location: " + url(request[1].equals("/post-cross") ? 1 : 0, "/destination") + "\r\n"
                        + "Set-Cookie: " + redirectCookie() + "=issued; Path=/destination; Secure; HttpOnly; SameSite=Lax\r\n";
                payload = "Redirect fixture";
                break;
            case "/destination":
                payload = html("native-destination-rendered", "Native destination café");
                break;
            case "/favicon.ico":
                status = 204; payload = "";
                break;
            default: throw new IOException("Unknown native fixture route");
        }
        final byte[] payloadBytes = payload.getBytes(StandardCharsets.UTF_8);
        final var out = socket.getOutputStream();
        out.write(("HTTP/1.1 " + status + " Fixture\r\nContent-Type: text/html; charset=UTF-8\r\n"
                + "Content-Length: " + payloadBytes.length + "\r\nCache-Control: no-store\r\nConnection: close\r\n"
                + extra + "\r\n").getBytes(StandardCharsets.US_ASCII));
        if (!"HEAD".equals(request[0]) && status != 204) out.write(payloadBytes);
        out.flush();
    }

    private void relaySocks(final Socket client) throws Exception {
        final var in = client.getInputStream(); final var out = client.getOutputStream();
        final String host;
        final int port;
        try {
            if (read(in) != 5) throw new IOException("Expected SOCKS5");
            final int count = read(in); boolean noAuth = false;
            for (int i = 0; i < count; i++) noAuth |= read(in) == 0;
            if (!noAuth) throw new IOException("Expected unauthenticated local SOCKS");
            out.write(new byte[]{5, 0}); out.flush();
            if (read(in) != 5 || read(in) != 1 || read(in) != 0) throw new IOException("Unsupported SOCKS command");
            final int type = read(in);
            host = type == 1 ? InetAddress.getByAddress(bytes(in, 4)).getHostAddress()
                    : type == 3 ? new String(bytes(in, read(in)), StandardCharsets.US_ASCII) : "";
            port = read(in) * 256 + read(in);
        } catch (java.net.SocketException | java.io.EOFException abandoned) {
            // A client closed before requesting a destination (for example a call canceled when
            // its viewer closed). Nothing reached a fixture origin; protocol errors still fail.
            socksHandshakeAbandoned.incrementAndGet();
            return;
        }
        int origin = -1;
        for (int i = 0; i < direct.length; i++) if (port == direct[i].getLocalPort()) origin = i;
        if (!host.equals("127.0.0.1") || origin < 0) { rejectedDestinations.incrementAndGet(); throw new IOException("Outside fixture"); }
        try (final var upstream = new Socket()) {
            sockets.add(upstream);
            upstream.connect(new InetSocketAddress("127.0.0.1", proxied[origin].getLocalPort()), 2000);
            upstream.setSoTimeout(5000);
            out.write(new byte[]{5, 0, 0, 1, 127, 0, 0, 1, 0, 0}); out.flush();
            final var back = relayWorkers.submit(() -> {
                try { copy(upstream.getInputStream(), out); }
                catch (IOException ignored) { /* Native navigation may close its transport after a full response. */ }
                finally { try { client.shutdownOutput(); } catch (IOException ignored) { } }
            });
            try { copy(in, upstream.getOutputStream()); }
            catch (java.net.SocketException peerClosed) {
                // Native certificate challenges and completed navigations may reset
                // this encrypted relay. Count those closures; the TLS HTTP collector
                // still rejects header/body/write failures, and tests require exact
                // completed receipts independently of transport-attempt counts.
                relayPeerClosures.incrementAndGet();
            }
            finally {
                try { upstream.shutdownOutput(); } catch (IOException ignored) { }
                try { back.get(5500, TimeUnit.MILLISECONDS); } catch (Exception error) { back.cancel(true); }
                sockets.remove(upstream);
            }
        }
    }

    private interface SocketHandler { void run(Socket socket) throws Exception; }
    private void listen(final ServerSocket server, final ThreadPoolExecutor workers, final AtomicInteger connections,
                        final SocketHandler handler) {
        final var listener = new Thread(() -> {
            while (!closed) {
                try {
                    final var socket = server.accept(); connections.incrementAndGet(); sockets.add(socket); socket.setSoTimeout(5000);
                    if (server == socks) socksClients.add(socket);
                    workers.execute(() -> {
                        try (socket) { handler.run(socket); }
                        catch (Exception error) { if (!closed) failure.compareAndSet(null, error); }
                        finally { sockets.remove(socket); socksClients.remove(socket); }
                    });
                } catch (Exception error) {
                    if (server == socks && proxyStopped && server.isClosed()) break;
                    if (!closed) failure.compareAndSet(null, error);
                }
            }
        }, "p026-native-fixture");
        listener.setDaemon(true); listeners.add(listener); listener.start();
    }
    private static ThreadPoolExecutor pool() {
        return new ThreadPoolExecutor(6, 6, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(24), runnable -> {
            final var thread = new Thread(runnable, "p026-native-worker"); thread.setDaemon(true); return thread;
        });
    }
    private static String html(final String title, final String body) {
        return "<!doctype html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<title>" + title + "</title><link rel='icon' href='data:,'></head><body style='margin:0'>" + body + "</body></html>";
    }
    private static int read(final InputStream in) throws IOException { final int value = in.read(); if (value < 0) throw new java.io.EOFException("Unexpected EOF"); return value; }
    private static byte[] bytes(final InputStream in, final int length) throws IOException {
        final byte[] result = new byte[length]; int offset = 0;
        while (offset < length) { final int count = in.read(result, offset, length - offset); if (count < 0) throw new java.io.EOFException("Unexpected EOF"); offset += count; }
        return result;
    }
    private static String line(final InputStream in) throws IOException {
        final var result = new ByteArrayOutputStream(); int value;
        while ((value = in.read()) != -1) {
            if (value == '\n') return result.toString(StandardCharsets.US_ASCII.name()).replace("\r", "");
            if (result.size() >= 16384) throw new IOException("Fixture line limit"); result.write(value);
        }
        return result.size() == 0 ? null : result.toString(StandardCharsets.US_ASCII.name());
    }
    private static void copy(final InputStream in, final OutputStream out) throws IOException { final byte[] buffer = new byte[8192]; int count; while ((count = in.read(buffer)) != -1) { out.write(buffer, 0, count); out.flush(); } }
    @Override public void close() {
        closed = true;
        for (final var server : direct) try { server.close(); } catch (IOException ignored) { }
        for (final var server : proxied) try { server.close(); } catch (IOException ignored) { }
        try { socks.close(); } catch (IOException ignored) { }
        for (final var socket : sockets) try { socket.close(); } catch (IOException ignored) { }
        httpWorkers.shutdownNow(); socksWorkers.shutdownNow(); relayWorkers.shutdownNow();
        for (final var thread : listeners) try { thread.join(1000); } catch (InterruptedException error) { Thread.currentThread().interrupt(); }
    }
    static final class Receipt {
        final int origin; final boolean proxied; final String method, path; final Map<String, String> headers; final byte[] body;
        Receipt(final int origin, final boolean proxied, final String method, final String path, final Map<String, String> headers, final byte[] body) {
            this.origin = origin; this.proxied = proxied; this.method = method; this.path = path; this.headers = headers; this.body = body;
        }
    }
}
