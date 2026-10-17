package crypto.crab.app.purl.tor.coverage;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.UUID;

import javax.net.ssl.SSLSocket;

import okhttp3.tls.HandshakeCertificates;
import okhttp3.tls.HeldCertificate;

/** Local-only destinations: SOCKS maps the approved public-facing fixture port to a second TLS port. */
public final class DirectIceLoopbackFixture implements Closeable {
    public static final String POST_BODY = "coverage=synthetic";
    public final HandshakeCertificates clientTls;
    private final ServerSocket direct;
    private final ServerSocket proxied;
    private final ServerSocket socks;
    private final DatagramSocket udp;
    private final Set<Socket> sockets = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final Set<Thread> listeners = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final ThreadPoolExecutor tlsWorkers = pool(8);
    private final ThreadPoolExecutor proxyWorkers = pool(8);
    private final ThreadPoolExecutor relayWorkers = pool(8);
    private final ConcurrentHashMap<String, AtomicInteger> counts = new ConcurrentHashMap<>();
    private volatile boolean closed;
    private volatile boolean stunReplies = true;
    private final AtomicReference<String> documentNonce = new AtomicReference<>();

    public DirectIceLoopbackFixture() throws Exception {
        final var certificate = new HeldCertificate.Builder().commonName("purl.invalid")
                .addSubjectAlternativeName("purl.invalid").addSubjectAlternativeName("127.0.0.1").build();
        final var serverTls = new HandshakeCertificates.Builder().heldCertificate(certificate).build();
        clientTls = new HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate()).build();
        final var loopback = InetAddress.getByName("127.0.0.1");
        direct = serverTls.sslContext().getServerSocketFactory().createServerSocket(0, 16, loopback);
        proxied = serverTls.sslContext().getServerSocketFactory().createServerSocket(0, 16, loopback);
        socks = new ServerSocket(0, 16, loopback);
        udp = new DatagramSocket(new InetSocketAddress(loopback, 0));
        listen("direct", direct, tlsWorkers, socket -> serveTls(socket, "direct"));
        listen("proxied", proxied, tlsWorkers, socket -> serveTls(socket, "proxied"));
        listen("socks", socks, proxyWorkers, this::serveSocks);
        startListener(() -> {
            while (!closed) {
                try {
                    final var packet = new DatagramPacket(new byte[2048], 2048);
                    udp.receive(packet);
                    increment("udp_packets");
                    // Reply only to RFC5389 Binding requests, preserving transaction ID.
                    final var data = packet.getData();
                    if (packet.getLength() >= 20 && data[0] == 0 && data[1] == 1
                            && data[4] == 0x21 && data[5] == 0x12 && data[6] == (byte) 0xa4 && data[7] == 0x42) {
                        increment("stun_requests");
                        if (!stunReplies) { increment("stun_dropped"); continue; }
                        final byte[] reply = new byte[32];
                        System.arraycopy(data, 0, reply, 0, 20);
                        reply[0] = 1; reply[1] = 1; reply[2] = 0; reply[3] = 12;
                        reply[20] = 0; reply[21] = 0x20; reply[22] = 0; reply[23] = 8;
                        reply[25] = 1;
                        final int port = packet.getPort() ^ 0x2112;
                        reply[26] = (byte) (port >>> 8); reply[27] = (byte) port;
                        final byte[] address = packet.getAddress().getAddress();
                        for (int i = 0; i < 4; i++) reply[28 + i] = (byte) (address[i] ^ data[4 + i]);
                        udp.send(new DatagramPacket(reply, reply.length, packet.getSocketAddress()));
                        increment("stun_responses");
                    }
                } catch (IOException ignored) { if (!closed) increment("udp_errors"); }
            }
        });
    }

    public String url(final String path) { return "https://127.0.0.1:" + direct.getLocalPort() + path; }
    public String domainUrl(final String path) { return "https://purl.invalid:" + direct.getLocalPort() + path; }
    public String websocketUrl() { return "wss://127.0.0.1:" + direct.getLocalPort() + "/ws"; }
    public String stunUrl() { return "stun:127.0.0.1:" + udp.getLocalPort(); }
    public String ownedDocumentUrl() { return url("/direct-ice"); }
    public String documentNonce() { return documentNonce.get(); }
    public void setStunReplies(boolean enabled) { stunReplies = enabled; }
    public int udpPort() { return udp.getLocalPort(); }
    public InetSocketAddress proxyEndpoint() { return new InetSocketAddress("127.0.0.1", socks.getLocalPort()); }
    public int count(final String key) { return counts.getOrDefault(key, new AtomicInteger()).get(); }
    public Map<String, Integer> snapshot() {
        final var result = new HashMap<String, Integer>();
        counts.forEach((key, value) -> result.put(key, value.get()));
        return result;
    }
    private void increment(final String key) { counts.computeIfAbsent(key, ignored -> new AtomicInteger()).incrementAndGet(); }

    private static ThreadPoolExecutor pool(final int size) {
        return new ThreadPoolExecutor(size, size, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(32), runnable -> {
            final var thread = new Thread(runnable, "purl-coverage-worker");
            thread.setDaemon(true);
            return thread;
        });
    }

    private void startListener(final Runnable runnable) {
        final var thread = new Thread(runnable, "purl-coverage-listener");
        thread.setDaemon(true);
        listeners.add(thread);
        thread.start();
    }

    private interface SocketHandler { void run(Socket socket) throws Exception; }
    private void listen(final String name, final ServerSocket server, final ThreadPoolExecutor workers,
                        final SocketHandler handler) {
        startListener(() -> {
            while (!closed) {
                try {
                    final var socket = server.accept();
                    increment(name + "_tcp");
                    socket.setSoTimeout(4000);
                    sockets.add(socket);
                    try {
                        workers.execute(() -> {
                            try (socket) { handler.run(socket); }
                            catch (Exception ignored) { if (!closed) increment(name + "_connection_errors"); }
                            finally { sockets.remove(socket); }
                        });
                    } catch (RuntimeException rejected) {
                        sockets.remove(socket); socket.close(); increment("capacity_rejections");
                    }
                } catch (IOException ignored) { if (!closed) increment("accept_errors"); }
            }
        });
    }

    private void serveSocks(final Socket client) throws Exception {
        final var in = client.getInputStream();
        final var out = client.getOutputStream();
        if (read(in) != 5) throw new IOException("Unsupported fixture protocol");
        int methods = read(in);
        boolean noAuth = false;
        for (int i = 0; i < methods; i++) noAuth |= read(in) == 0;
        if (!noAuth) throw new IOException("Unsupported fixture authentication");
        out.write(new byte[]{5, 0}); out.flush();
        if (read(in) != 5 || read(in) != 1 || read(in) != 0) throw new IOException("Unsupported fixture command");
        final int type = read(in);
        final String host;
        if (type == 3) {
            host = new String(readBytes(in, read(in)), StandardCharsets.US_ASCII);
            if ("purl.invalid".equals(host)) increment("socks_fixture_domain");
        } else if (type == 1) {
            host = InetAddress.getByAddress(readBytes(in, 4)).getHostAddress();
        } else {
            throw new IOException("Unsupported fixture address");
        }
        final int port = (read(in) << 8) | read(in);
        if (!("127.0.0.1".equals(host) || "purl.invalid".equals(host)) || port != direct.getLocalPort()) {
            increment("socks_rejected_destination");
            throw new IOException("Destination outside fixture");
        }
        try (final var upstream = new Socket()) {
            sockets.add(upstream);
            upstream.connect(new InetSocketAddress("127.0.0.1", proxied.getLocalPort()), 2000);
            upstream.setSoTimeout(4000);
            out.write(new byte[]{5, 0, 0, 1, 127, 0, 0, 1, 0, 0}); out.flush();
            final var back = relayWorkers.submit(() -> {
                try { copy(upstream.getInputStream(), out); }
                catch (IOException ignored) { }
                finally { try { client.shutdownOutput(); } catch (IOException ignored) { } }
            });
            try { copy(in, upstream.getOutputStream()); }
            finally {
                try { upstream.shutdownOutput(); } catch (IOException ignored) { }
                try { back.get(4500, TimeUnit.MILLISECONDS); } catch (Exception ignored) { back.cancel(true); }
                sockets.remove(upstream);
            }
        }
    }

    private void serveTls(final Socket socket, final String channel) throws Exception {
        ((SSLSocket) socket).startHandshake();
        increment(channel + "_tls");
        final var in = socket.getInputStream();
        final String request = line(in);
        if (request == null) return;
        final String[] parts = request.split(" ");
        if (parts.length < 2) throw new IOException("Malformed fixture request");
        final String path = parts[1].split("\\?", 2)[0];
        final var headers = new HashMap<String, String>();
        for (int count = 0; count < 100; count++) {
            final String header = line(in);
            if (header == null || header.isEmpty()) break;
            final int colon = header.indexOf(':');
            if (colon > 0) headers.put(header.substring(0, colon).toLowerCase(java.util.Locale.ROOT), header.substring(colon + 1).trim());
            if (count == 99) throw new IOException("Fixture header limit");
        }
        final int size = Integer.parseInt(headers.getOrDefault("content-length", "0"));
        if (size < 0 || size > 4096) throw new IOException("Fixture body limit");
        final String body = new String(readBytes(in, size), StandardCharsets.UTF_8);
        increment(channel + "_http");
        final String bucket = bucket(path);
        increment(channel + "_" + bucket);
        if ("POST".equals(parts[0]) && POST_BODY.equals(body)) increment(channel + "_post_body_ok");
        final var out = socket.getOutputStream();
        if ("/ws".equals(path) && headers.containsKey("sec-websocket-key")) {
            final String accept = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest(
                    (headers.get("sec-websocket-key") + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.US_ASCII)));
            out.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: " + accept + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            out.write(new byte[]{(byte) 0x81, 2, 'o', 'k'}); out.flush();
            // Keep the handshake and fixed greeting observable; no arbitrary echo/body logging.
            return;
        }
        final String content;
        final String mime;
        String extra = "";
        int status = 200;
        if ("/redirect".equals(path)) { status = 302; extra = "Location: /redirected\r\n"; }
        if ("/direct-ice".equals(path)) {
            final String nonce = UUID.randomUUID().toString();
            documentNonce.set(nonce);
            content = "<!doctype html><html><head><title>direct-ice-owned</title></head><body>Owned synthetic ICE fixture"
                    + "<script>window.p046Document=\"" + nonce + "\";</script></body></html>";
            mime = "text/html";
        } else if ("/page".equals(path)) {
            content = "<!doctype html><html><head><title>coverage-page</title><link rel='stylesheet' href='/style'>"
                    + "<script>window.addEventListener('message',e=>{if(e.data==='coverage-frame')window.fixtureFrame=1;});</script>"
                    + "<script src='/script'></script></head><body><iframe src='/frame'></iframe>"
                    + "<img src='/image'><script>window.fixtureExecuted=1;</script>Fixture</body></html>";
            mime = "text/html";
        } else if ("/page-shadow-frame".equals(path)) {
            // Parser-inserted about:blank frame inside a declarative shadow root.
            content = "<!doctype html><html><head><title>coverage-page</title></head><body><div id=host><template shadowrootmode=open><iframe></iframe></template></div><script>"
                    + "window.parserRtc=0;try{var W=document.getElementById('host').shadowRoot.querySelector('iframe').contentWindow||window[0];"
                    + "if(W&&typeof W.RTCPeerConnection==='function'){var c=new W.RTCPeerConnection({iceServers:[{urls:'"
                    + stunUrl() + "'}]});c.createDataChannel('fixture');c.createOffer().then(function(o){return c.setLocalDescription(o);});window.parserPeer=c;window.parserRtc=1;}}catch(e){window.parserRtc=2;}"
                    + "</script>Fixture</body></html>";
            mime = "text/html";
        } else if ("/page-parser-frame".equals(path)) {
            // Parser-inserted about:blank frame used by the next inline script (no DOM insertion call).
            content = "<!doctype html><html><head><title>coverage-page</title></head><body><iframe></iframe><script>"
                    + "window.parserRtc=0;try{var W=window[0];if(W&&typeof W.RTCPeerConnection==='function'){var c=new W.RTCPeerConnection({iceServers:[{urls:'"
                    + stunUrl() + "'}]});c.createDataChannel('fixture');c.createOffer().then(function(o){return c.setLocalDescription(o);});window.parserPeer=c;window.parserRtc=1;}}catch(e){window.parserRtc=2;}"
                    + "</script>Fixture</body></html>";
            mime = "text/html";
        } else if ("/frame".equals(path)) { content = "<!doctype html><html><body>Frame<script>parent.postMessage('coverage-frame','*');</script></body></html>"; mime = "text/html";
        } else if ("/script".equals(path)) { content = "window.fixtureExternalScript=1;"; mime = "application/javascript";
        } else if ("/worker".equals(path)) {
            content = "self.addEventListener('install',e=>self.skipWaiting());self.addEventListener('activate',e=>e.waitUntil(self.clients.claim()));self.addEventListener('fetch',e=>{});";
            mime = "application/javascript"; extra += "Service-Worker-Allowed: /\r\n";
        } else if ("/style".equals(path)) { content = "body{color:black}"; mime = "text/css";
        } else if ("/image".equals(path)) { content = "<svg xmlns='http://www.w3.org/2000/svg' width='1' height='1'/>"; mime = "image/svg+xml";
        } else { content = "<!doctype html><html><head><title>coverage-" + bucket + "</title></head><body>Fixture</body></html>"; mime = "text/html"; }
        final byte[] payload = content.getBytes(StandardCharsets.UTF_8);
        out.write(("HTTP/1.1 " + status + (status == 302 ? " Found" : " OK") + "\r\nContent-Type: " + mime
                + "; charset=UTF-8\r\nContent-Length: " + payload.length + "\r\nCache-Control: no-store\r\nConnection: close\r\n" + extra + "\r\n").getBytes(StandardCharsets.US_ASCII));
        out.write(payload); out.flush();
    }

    private static String bucket(final String path) {
        switch (path) {
            case "/direct-ice": return "direct_ice";
            case "/page": return "page"; case "/frame": return "frame"; case "/image": return "image";
            case "/style": return "style"; case "/script": return "script"; case "/post": return "post";
            case "/redirect": return "redirect"; case "/redirected": return "redirected";
            case "/worker": return "worker"; case "/ws": return "ws"; case "/control": return "control";
            default: return "other";
        }
    }

    private static int read(final InputStream in) throws IOException { final int value = in.read(); if (value < 0) throw new IOException("Fixture EOF"); return value; }
    private static byte[] readBytes(final InputStream in, final int length) throws IOException {
        final byte[] result = new byte[length];
        for (int offset = 0; offset < length;) { int count = in.read(result, offset, length - offset); if (count < 0) throw new IOException("Fixture EOF"); offset += count; }
        return result;
    }
    private static String line(final InputStream in) throws IOException {
        final var result = new ByteArrayOutputStream();
        for (int size = 0; size < 8192; size++) { int value = in.read(); if (value == -1 && size == 0) return null; if (value == -1 || value == '\n') return result.toString("US-ASCII").replace("\r", ""); result.write(value); }
        throw new IOException("Fixture line limit");
    }
    private static void copy(final InputStream in, final OutputStream out) throws IOException {
        final byte[] buffer = new byte[8192]; int length;
        while ((length = in.read(buffer)) != -1) { out.write(buffer, 0, length); out.flush(); }
    }

    /** Source-selected assertion, after close: a deadline alone is not termination. */
    public boolean isRetired() {
        return closed && listeners.stream().noneMatch(Thread::isAlive)
                && tlsWorkers.isTerminated() && proxyWorkers.isTerminated() && relayWorkers.isTerminated();
    }

    @Override public void close() throws IOException {
        closed = true;
        direct.close(); proxied.close(); socks.close(); udp.close();
        for (final var socket : sockets) try { socket.close(); } catch (IOException ignored) { }
        tlsWorkers.shutdownNow(); proxyWorkers.shutdownNow(); relayWorkers.shutdownNow();
        try {
            for (final var thread : listeners) thread.join(1000);
            tlsWorkers.awaitTermination(2, TimeUnit.SECONDS);
            proxyWorkers.awaitTermination(2, TimeUnit.SECONDS);
            relayWorkers.awaitTermination(2, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
    }
}
