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

/** Bounded opt-in local HTTP/WS fixture. It never forwards an outside destination. */
public final class HttpPrivacyFixture implements Closeable {
    private final ServerSocket direct, proxied, socks;
    private final DatagramSocket udp;
    private final Set<Socket> sockets = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final Set<Socket> proxySockets = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final Set<WsSession> sessions = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final Set<String> approvedHintHosts = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final Set<String> approvedExampleHosts = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final Set<Thread> listeners = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final ThreadPoolExecutor httpWorkers = pool(12), proxyWorkers = pool(12), relays = pool(12);
    private final ConcurrentHashMap<String, AtomicInteger> counts = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String[]> hintDocuments = new ConcurrentHashMap<>();
    private volatile boolean closed, proxyOnline = true;

    public HttpPrivacyFixture() throws Exception {
        final var loopback = InetAddress.getByName("127.0.0.1");
        direct = new ServerSocket(0, 32, loopback);
        proxied = new ServerSocket(0, 32, loopback);
        socks = new ServerSocket(0, 32, loopback);
        udp = new DatagramSocket(new InetSocketAddress(loopback, 0));
        listen("direct", direct, httpWorkers, socket -> serveHttp(socket, "direct"));
        listen("proxied", proxied, httpWorkers, socket -> serveHttp(socket, "proxied"));
        listen("socks", socks, proxyWorkers, this::serveSocks);
        listener(() -> {
            while (!closed) {
                try {
                    final var packet = new DatagramPacket(new byte[2048], 2048);
                    udp.receive(packet);
                    increment("udp_packets");
                    final var data = packet.getData();
                    if (packet.getLength() >= 20 && data[0] == 0 && data[1] == 1
                            && data[4] == 0x21 && data[5] == 0x12 && data[6] == (byte) 0xa4 && data[7] == 0x42) {
                        increment("stun_requests");
                        final byte[] reply = new byte[32];
                        System.arraycopy(data, 0, reply, 0, 20);
                        reply[0] = 1; reply[1] = 1; reply[2] = 0; reply[3] = 12;
                        reply[20] = 0; reply[21] = 0x20; reply[22] = 0; reply[23] = 8; reply[25] = 1;
                        final int port = packet.getPort() ^ 0x2112;
                        reply[26] = (byte) (port >>> 8); reply[27] = (byte) port;
                        final byte[] address = packet.getAddress().getAddress();
                        for (int i = 0; i < 4; i++) reply[28 + i] = (byte) (address[i] ^ data[4 + i]);
                        udp.send(new DatagramPacket(reply, reply.length, packet.getSocketAddress()));
                    }
                } catch (IOException expected) { if (!closed) increment("udp_errors"); }
            }
        });
    }

    public String url(final String path) { return "http://localhost:" + direct.getLocalPort() + path; }
    public String crossUrl(final String path) { return "http://127.0.0.1:" + direct.getLocalPort() + path; }
    public String domainUrl(final String host, final String path) { return "http://" + host + ":" + direct.getLocalPort() + path; }
    public String websocketUrl() { return "ws://localhost:" + direct.getLocalPort() + "/ws"; }
    public String domainWebsocketUrl(final String host) { return "ws://" + host + ":" + direct.getLocalPort() + "/ws"; }
    public String stunUrl() { return "stun:127.0.0.1:" + udp.getLocalPort(); }
    public int udpPort() { return udp.getLocalPort(); }
    public int destinationPort() { return direct.getLocalPort(); }
    /** DNS investigation only: exact generated documentation names, never forwarded externally. */
    public void approveExampleHostname(final String host) {
        if (!host.matches("p041-[a-z]+-[0-9a-f]+\\.example\\.com") || approvedExampleHosts.size() >= 32)
            throw new IllegalArgumentException("Bounded generated example hostname required");
        approvedExampleHosts.add(host);
    }
    /** Hint-only exact synthetic names. This set NEVER supplies SOCKS forwarding authority. */
    public synchronized void approveHintHostname(final String host) {
        final String cell = "p041-(direct|tor)(static|dynamic)";
        final String nonce = "-[0-9a-f]{1,16}";
        if (!(host.matches(cell + "ordinary" + nonce + "\\.example\\.com")
                || host.matches(cell + "onion" + nonce + "\\.aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaam2dqd\\.onion")
                || host.matches(cell + "i2p" + nonce + "\\.p049\\.i2p")) || approvedHintHosts.size() >= 32)
            throw new IllegalArgumentException("Bounded generated hint-only hostname required");
        approvedHintHosts.add(host);
    }
    public InetSocketAddress endpoint() { return new InetSocketAddress("127.0.0.1", socks.getLocalPort()); }
    /** Twelve exact synthetic documents, configured before navigation; never arbitrary HTML/headers. */
    public synchronized void registerHintDocument(final String path, final String host,
                                                  final boolean staticHint, final boolean headerOff) {
        if (!path.matches("/hint-[a-z]{1,32}") || !(approvedExampleHosts.contains(host) || approvedHintHosts.contains(host))
                || hintDocuments.containsKey(path) || hintDocuments.size() >= 12)
            throw new IllegalArgumentException("Bounded approved hint document required");
        final String link = staticHint ? "<link rel='dns-prefetch' href='//" + host + "'>" : "";
        hintDocuments.put(path, new String[]{"<!doctype html><html><head><title>p041-page</title>" + link
                + "</head><body>Controlled hint fixture</body></html>", headerOff ? "off" : "absent"});
    }
    public int count(final String key) { return counts.getOrDefault(key, new AtomicInteger()).get(); }
    public Map<String, Integer> snapshot() {
        final var result = new HashMap<String, Integer>();
        counts.forEach((key, value) -> result.put(key, value.get()));
        return result;
    }
    public int activeWebsockets(final String channel) {
        int result = 0;
        for (final var session : sessions) if (session.channel.equals(channel)) result++;
        return result;
    }
    public void sendToEstablished(final String phase) {
        if (!phase.matches("[a-z_]{1,32}")) throw new IllegalArgumentException("Synthetic phase only");
        for (final var session : sessions) {
            try { session.text("phase:" + phase); increment(session.channel + "_ws_sent_" + phase); }
            catch (IOException expected) { increment(session.channel + "_ws_send_failed_" + phase); }
        }
    }
    /** Hard outage is separate from a synthetic controller state change; endpoint stays reserved. */
    public void setProxyOnline(final boolean online) {
        proxyOnline = online;
        if (!online) for (final var socket : proxySockets) try { socket.close(); } catch (IOException ignored) { }
    }
    private void increment(final String key) { counts.computeIfAbsent(key, ignored -> new AtomicInteger()).incrementAndGet(); }
    private static ThreadPoolExecutor pool(final int size) {
        return new ThreadPoolExecutor(size, size, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(48), runnable -> {
            final var thread = new Thread(runnable, "purl-privacy-worker"); thread.setDaemon(true); return thread;
        });
    }
    private void listener(final Runnable runnable) {
        final var thread = new Thread(runnable, "purl-privacy-listener");
        thread.setDaemon(true); listeners.add(thread); thread.start();
    }
    private interface Handler { void run(Socket socket) throws Exception; }
    private void listen(final String name, final ServerSocket server, final ThreadPoolExecutor workers, final Handler handler) {
        listener(() -> {
            while (!closed) {
                try {
                    final var socket = server.accept();
                    increment(name + "_tcp");
                    socket.setSoTimeout(60000);
                    sockets.add(socket);
                    if (!"direct".equals(name)) proxySockets.add(socket);
                    try {
                        workers.execute(() -> {
                            try (socket) { handler.run(socket); }
                            catch (Exception expected) { if (!closed) increment(name + "_ended"); }
                            finally { sockets.remove(socket); proxySockets.remove(socket); }
                        });
                    } catch (RuntimeException rejected) {
                        sockets.remove(socket); proxySockets.remove(socket); socket.close(); increment("capacity_rejections");
                    }
                } catch (IOException expected) { if (!closed) increment("accept_errors"); }
            }
        });
    }
    private void serveSocks(final Socket client) throws Exception {
        final var in = client.getInputStream(); final var out = client.getOutputStream();
        if (read(in) != 5) throw new IOException("Fixture SOCKS version");
        final int methods = read(in); boolean noAuth = false;
        for (int i = 0; i < methods; i++) noAuth |= read(in) == 0;
        if (!noAuth) throw new IOException("Fixture SOCKS auth");
        out.write(new byte[]{5, 0}); out.flush();
        if (read(in) != 5 || read(in) != 1 || read(in) != 0) throw new IOException("Fixture SOCKS command");
        final int type = read(in); final String host;
        if (type == 3) {
            host = new String(bytes(in, read(in)), StandardCharsets.US_ASCII);
            increment("socks_domain");
            if (host.endsWith(".purl.invalid") || host.equals("purl.invalid")) increment("socks_reserved_domain");
            if (approvedExampleHosts.contains(host)) increment("socks_example_domain");
        } else if (type == 1) host = InetAddress.getByAddress(bytes(in, 4)).getHostAddress();
        else if (type == 4) host = InetAddress.getByAddress(bytes(in, 16)).getHostAddress();
        else throw new IOException("Fixture SOCKS address");
        final int port = (read(in) << 8) | read(in);
        if (!(host.equals("localhost") || host.equals("127.0.0.1") || host.equals("::1") || host.equals("0:0:0:0:0:0:0:1")
                || host.equals("purl.invalid") || host.endsWith(".purl.invalid") || approvedExampleHosts.contains(host)) || port != direct.getLocalPort()) {
            increment("outside_destination_rejected");
            throw new IOException("Outside fixture");
        }
        if (!proxyOnline) {
            increment("socks_outage_refused");
            out.write(new byte[]{5, 1, 0, 1, 127, 0, 0, 1, 0, 0}); out.flush(); return;
        }
        try (final var upstream = new Socket()) {
            sockets.add(upstream); proxySockets.add(upstream);
            try {
                upstream.connect(new InetSocketAddress("127.0.0.1", proxied.getLocalPort()), 2000);
                upstream.setSoTimeout(60000);
                if (!proxyOnline) return;
                out.write(new byte[]{5, 0, 0, 1, 127, 0, 0, 1, 0, 0}); out.flush();
                final var back = relays.submit(() -> {
                    try { copy(upstream.getInputStream(), out); } catch (IOException expected) { }
                    finally { try { client.shutdownOutput(); } catch (IOException ignored) { } }
                });
                try { copy(in, upstream.getOutputStream()); }
                finally {
                    try { upstream.shutdownOutput(); } catch (IOException ignored) { }
                    try { back.get(2000, TimeUnit.MILLISECONDS); } catch (Exception expected) { back.cancel(true); }
                }
            } finally { sockets.remove(upstream); proxySockets.remove(upstream); }
        }
    }
    private void serveHttp(final Socket socket, final String channel) throws Exception {
        final var in = new java.io.PushbackInputStream(socket.getInputStream(), 1);
        final int initial = in.read();
        if (initial < 0) return;
        // DNS-only WSS/HTTPS probes intentionally offer TLS to this plain local listener.
        // Refuse it before binary ClientHello bytes can become HTTP/path counters.
        if (initial == 0x16 || initial >= 0x80) {
            increment(channel + "_non_http_input");
            return;
        }
        in.unread(initial);
        final String request = line(in);
        if (request == null) return;
        final String[] parts = request.split(" ");
        if (parts.length != 3 || !(parts[0].equals("GET") || parts[0].equals("POST"))
                || !parts[1].startsWith("/") || !parts[2].equals("HTTP/1.1")) {
            increment(channel + "_non_http_input");
            return;
        }
        final String path = parts[1].split("\\?", 2)[0];
        final var headers = new HashMap<String, String>();
        for (int i = 0; i < 80; i++) {
            final String header = line(in);
            if (header == null || header.isEmpty()) break;
            final int colon = header.indexOf(':');
            if (colon > 0) headers.put(header.substring(0, colon).toLowerCase(java.util.Locale.ROOT), header.substring(colon + 1).trim());
            if (i == 79) throw new IOException("Fixture header bound");
        }
        final int length = Integer.parseInt(headers.getOrDefault("content-length", "0"));
        if (length < 0 || length > 4096) throw new IOException("Fixture body bound");
        bytes(in, length);
        increment(channel + "_http");
        increment(channel + "_" + path.substring(1).replace('-', '_'));
        if (path.equals("/ws") && headers.containsKey("sec-websocket-key")) {
            final String accept = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest(
                    (headers.get("sec-websocket-key") + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.US_ASCII)));
            final var out = socket.getOutputStream();
            out.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: "
                    + accept + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII)); out.flush();
            final var session = new WsSession(socket, channel);
            sessions.add(session); increment(channel + "_ws_open");
            try {
                session.text("hello");
                for (int n = 0; n < 64; n++) {
                    final int first = read(in), second = read(in), opcode = first & 15;
                    int size = second & 127;
                    if (size == 126) size = (read(in) << 8) | read(in);
                    if (size > 256 || size == 127 || (second & 128) == 0) throw new IOException("Fixture WS frame bound");
                    final byte[] mask = bytes(in, 4), payload = bytes(in, size);
                    for (int i = 0; i < size; i++) payload[i] ^= mask[i % 4];
                    if (opcode == 8) return;
                    if (opcode != 1) continue;
                    final String text = new String(payload, StandardCharsets.UTF_8);
                    if (text.matches("ack:[a-z_]{1,32}")) {
                        final String label = text.substring(4);
                        increment(channel + "_ws_ack_" + label);
                        session.text("echo:" + label);
                    } else increment("unexpected_ws_payload");
                }
                increment("ws_frame_bound_reached");
            } finally { sessions.remove(session); increment(channel + "_ws_closed"); }
            return;
        }
        final String body, mime;
        String extra = "";
        final var hintDocument = hintDocuments.get(path);
        if (hintDocument != null) {
            body = hintDocument[0]; mime = "text/html";
            if (hintDocument[1].equals("off")) {
                extra = "X-DNS-Prefetch-Control: off\r\n";
                increment(channel + "_hint_header_off");
            }
        } else if (path.equals("/page")) {
            body = "<!doctype html><html><head><title>p041-page</title></head><body>Local privacy fixture<script>window.p041={};</script></body></html>";
            mime = "text/html";
        } else if (path.equals("/frame")) {
            body = "<!doctype html><html><body><script>var result={type:'p041-frame',rtc:typeof RTCPeerConnection==='function'?1:0,ok:0};"
                    + "var w=new WebSocket('ws://127.0.0.1:" + direct.getLocalPort() + "/ws');"
                    + "w.onmessage=e=>{if(e.data==='hello')w.send('ack:frame');if(e.data==='echo:frame'){result.ok=1;parent.postMessage(result,'*');w.close();}};"
                    + "w.onerror=()=>{result.error=1;parent.postMessage(result,'*');};</script></body></html>";
            mime = "text/html";
        } else if (path.equals("/dedicated-worker")) {
            body = "self.onmessage=()=>{fetch('/dedicated-fetch').then(r=>r.text()).then(v=>self.postMessage({ok:v==='p041-ok'?1:0})).catch(()=>self.postMessage({error:1}));};";
            mime = "application/javascript";
        } else if (path.equals("/service-worker")) {
            body = "self.addEventListener('install',e=>e.waitUntil(self.skipWaiting()));"
                    + "self.addEventListener('activate',e=>e.waitUntil(self.clients.claim()));"
                    + "self.addEventListener('message',e=>e.waitUntil(fetch('/sw-fetch').then(r=>r.text()).then(v=>e.ports[0].postMessage({ok:v==='p041-ok'?1:0})).catch(()=>e.ports[0].postMessage({error:1}))));";
            mime = "application/javascript"; extra = "Service-Worker-Allowed: /\r\n";
        } else { body = "p041-ok"; mime = "text/plain"; }
        final byte[] payload = body.getBytes(StandardCharsets.UTF_8);
        final var out = socket.getOutputStream();
        out.write(("HTTP/1.1 200 OK\r\nContent-Type: " + mime + "; charset=UTF-8\r\nContent-Length: " + payload.length
                + "\r\nCache-Control: no-store\r\nConnection: close\r\nAccess-Control-Allow-Origin: *\r\n" + extra + "\r\n").getBytes(StandardCharsets.US_ASCII));
        out.write(payload); out.flush();
    }
    private static final class WsSession {
        final Socket socket; final String channel;
        WsSession(final Socket socket, final String channel) { this.socket = socket; this.channel = channel; }
        synchronized void text(final String message) throws IOException {
            final byte[] payload = message.getBytes(StandardCharsets.UTF_8);
            if (payload.length > 125) throw new IOException("Fixture server WS bound");
            final var out = socket.getOutputStream();
            out.write(0x81); out.write(payload.length); out.write(payload); out.flush();
        }
    }
    private static int read(final InputStream in) throws IOException {
        final int value = in.read(); if (value < 0) throw new IOException("Fixture EOF"); return value;
    }
    private static byte[] bytes(final InputStream in, final int length) throws IOException {
        final byte[] result = new byte[length];
        for (int offset = 0; offset < length;) { final int n = in.read(result, offset, length - offset); if (n < 0) throw new IOException("Fixture EOF"); offset += n; }
        return result;
    }
    private static String line(final InputStream in) throws IOException {
        final var result = new ByteArrayOutputStream();
        for (int n = 0; n < 8192; n++) {
            final int value = in.read();
            if (value == -1 && n == 0) return null;
            if (value == -1 || value == '\n') return result.toString("US-ASCII").replace("\r", "");
            result.write(value);
        }
        throw new IOException("Fixture line bound");
    }
    private static void copy(final InputStream in, final OutputStream out) throws IOException {
        final byte[] buffer = new byte[8192]; int n;
        while ((n = in.read(buffer)) != -1) { out.write(buffer, 0, n); out.flush(); }
    }
    public void assertHealthy() {
        if (count("capacity_rejections") != 0 || count("outside_destination_rejected") != 0
                || count("accept_errors") != 0 || count("udp_errors") != 0 || count("unexpected_ws_payload") != 0
                || count("ws_frame_bound_reached") != 0) throw new AssertionError("Fixture validity counters: " + snapshot());
    }
    @Override public void close() throws IOException {
        closed = true;
        direct.close(); proxied.close(); socks.close(); udp.close();
        for (final var socket : sockets) try { socket.close(); } catch (IOException ignored) { }
        httpWorkers.shutdownNow(); proxyWorkers.shutdownNow(); relays.shutdownNow();
        try {
            for (final var thread : listeners) thread.join(1000);
            final boolean httpDone = httpWorkers.awaitTermination(2, TimeUnit.SECONDS);
            final boolean proxyDone = proxyWorkers.awaitTermination(2, TimeUnit.SECONDS);
            final boolean relayDone = relays.awaitTermination(2, TimeUnit.SECONDS);
            if (!httpDone || !proxyDone || !relayDone) throw new IOException("Fixture workers did not terminate");
        } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new IOException("Fixture cleanup interrupted", interrupted); }
    }
}
