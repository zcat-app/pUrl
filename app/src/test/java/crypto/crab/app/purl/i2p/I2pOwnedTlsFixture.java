package crypto.crab.app.purl.i2p;

import net.i2p.client.I2PClientFactory;
import net.i2p.client.streaming.I2PSocket;
import net.i2p.client.streaming.I2PSocketManagerFactory;
import net.i2p.client.streaming.IncomingConnectionFilter;
import net.i2p.crypto.SigType;
import net.i2p.router.Router;
import net.i2p.router.transport.ntcp.NTCPWireBudget;
import net.i2p.router.transport.ntcp.WireBudget;
import okhttp3.tls.HeldCertificate;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;

/** Host-only owned functional endpoint. Never in an app/test APK or an ordinary JUnit run.
 * prepare/serve are explicit main invocations; all keys/state live in ignored private storage.
 */
public final class I2pOwnedTlsFixture {
    private static final char[] PASSWORD = "owned-synthetic-fixture-only".toCharArray();
    private static final String[] NAMES = {"purl-good.i2p", "purl-wrong-host.i2p", "purl-untrusted.i2p"};
    private static Path root;
    private static final long LIFETIME_MS = TimeUnit.MINUTES.toMillis(15);
    private static long deadline;
    private static int connections, receipts;
    private static long responseBytes;
    private static String debuggerNonce;
    private static DebuggerHold debuggerHold;
    private static final Object DEBUGGER_LOCK = new Object();
    private static final class DebuggerHold {
        final CountDownLatch release = new CountDownLatch(1);
        boolean released;
    }
    private I2pOwnedTlsFixture() { }

    public static void main(String[] args) throws Exception {
        if (args.length != 2 || !Set.of("prepare", "serve").contains(args[0]))
            throw new IllegalArgumentException("prepare|serve ABSOLUTE_OWNED_SCRATCH_DIRECTORY");
        root = Path.of(args[1]);
        if (!root.isAbsolute() || Files.isSymbolicLink(root)) throw new IOException("Owned absolute directory required");
        System.setProperty("jbigi.enable", "false"); System.setProperty("jcpuid.enable", "false");
        final var ownedRouter = root.resolve("router").toString();
        for (final var part : List.of("base", "config", "router", "app", "log", "pid"))
            System.setProperty("i2p.dir." + part, ownedRouter);
        System.setProperty("i2p.dir.temp", root.resolve("router/tmp").toString());
        System.setProperty("router.configLocation", root.resolve("router/router.config").toString());
        if (args[0].equals("prepare")) { prepare(); return; }
        if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Prepared fixture required");
        final var nonce = root.resolve("debugger-nonce");
        if (Files.exists(nonce, LinkOption.NOFOLLOW_LINKS)) {
            if (!Files.isRegularFile(nonce, LinkOption.NOFOLLOW_LINKS) || Files.size(nonce) != 32)
                throw new IOException("Owned debugger nonce shape");
            debuggerNonce = Files.readString(nonce, StandardCharsets.US_ASCII);
            if (!debuggerNonce.matches("[a-f0-9]{32}")) throw new IOException("Owned debugger nonce format");
        }
        deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(LIFETIME_MS);
        final var watchdog = new Thread(() -> {
            while (System.nanoTime() < deadline) try { Thread.sleep(100); } catch (InterruptedException ignored) { }
            Runtime.getRuntime().halt(92);
        }, "owned-i2p-fixture-deadline");
        watchdog.setDaemon(true); watchdog.start();
        try { serve(); }
        catch (Throwable failed) {
            // Router threads are non-daemon: an uncaught main exception alone
            // leaves this diagnostic endpoint process alive without readiness.
            // This is the owned host fixture, never the production worker.
            try {
                Files.writeString(root.resolve("terminal-failure"), failed.getClass().getName() + "\n",
                        StandardCharsets.US_ASCII, StandardOpenOption.CREATE_NEW);
                failed.printStackTrace();
            } finally { Runtime.getRuntime().halt(95); }
        }
    }

    private static void prepare() throws Exception {
        Files.createDirectory(root, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
        Files.createDirectory(root.resolve("router"));
        final long now = System.currentTimeMillis();
        final var ca = new HeldCertificate.Builder().commonName("pURL owned functional fixture CA")
                .certificateAuthority(1).validityInterval(now - 86400000L, now + 172800000L).build();
        final var other = new HeldCertificate.Builder().commonName("pURL deliberately untrusted fixture CA")
                .certificateAuthority(1).validityInterval(now - 86400000L, now + 172800000L).build();
        Files.writeString(root.resolve("ca.pem"), ca.certificatePem(), StandardCharsets.US_ASCII, StandardOpenOption.CREATE_NEW);
        final var rows = new StringBuilder();
        for (int i = 0; i < NAMES.length; i++) {
            final net.i2p.data.Destination destination;
            try (final var out = Files.newOutputStream(root.resolve(i + ".keys"), StandardOpenOption.CREATE_NEW)) {
                destination = I2PClientFactory.createClient().createDestination(out, SigType.EdDSA_SHA512_Ed25519);
            }
            checkDestination(destination.toBase64(), NAMES[i]);
            final var cert = new HeldCertificate.Builder().commonName(NAMES[i])
                    .validityInterval(now - 86400000L, now + 172800000L)
                    .addSubjectAlternativeName(i == 1 ? "wrong.invalid" : NAMES[i]);
            if (i != 1) cert.addSubjectAlternativeName(destination.toBase32());
            final var issuer = i == 2 ? other : ca;
            final var leaf = cert.signedBy(issuer).build();
            final var store = KeyStore.getInstance("PKCS12"); store.load(null, PASSWORD);
            store.setKeyEntry("fixture", leaf.keyPair().getPrivate(), PASSWORD,
                    new java.security.cert.Certificate[]{leaf.certificate(), issuer.certificate()});
            try (final var out = Files.newOutputStream(root.resolve(i + ".p12"), StandardOpenOption.CREATE_NEW)) { store.store(out, PASSWORD); }
            rows.append(NAMES[i]).append('\t').append(destination.toBase32()).append('\t').append(destination.toBase64()).append('\n');
        }
        Files.writeString(root.resolve("destinations.tsv"), rows, StandardCharsets.US_ASCII, StandardOpenOption.CREATE_NEW);
        Files.write(root.resolve("router/router.config"), I2pRouterPolicy.initialConfig(), StandardOpenOption.CREATE_NEW);
        for (final var relative : List.of("certificates/reseed/admin_at_stormycloud.org.crt", "certificates/ssl/isrgrootx1.crt")) {
            final var to = root.resolve("router").resolve(relative); Files.createDirectories(to.getParent());
            Files.copy(Path.of("app/src/main/assets/i2p-router").resolve(relative), to);
        }
        System.out.println("Owned fixture prepared: three public test Destinations; ephemeral CA/keys stay in scratch storage.");
    }

    private static void checkDestination(String destination, String name) throws IOException {
        crypto.crab.app.purl.ui.web.I2pRoutePolicy.validateMapping(name, destination);
    }

    private static void check() throws IOException {
        if (System.nanoTime() >= deadline) throw new IOException("Owned fixture lifetime expired");
    }
    private static synchronized void receipt(int id, String event, int length) throws IOException {
        if (++receipts > 512) throw new IOException("Fixture receipt bound");
        Files.writeString(root.resolve("receipts.tsv"), System.currentTimeMillis() + "\t" + id + "\t" + event + "\t" + length + "\n",
                StandardCharsets.US_ASCII, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    private static void serve() throws Exception {
        final var state = root.resolve("router");
        // This host fixture is separate from the Android production process/cardinality.
        final var router = new Router(I2pRouterPolicy.environment(state)); router.setKillVMOnEnd(false);
        final var context = router.getContext();
        I2pRouterPolicy.requireConfigured(context, state);
        final var budget = new WireBudget(cause -> {
            Runtime.getRuntime().halt(93);
        });
        NTCPWireBudget.install(context, budget); router.runRouter();
        while (router.getRouterIdentity() == null || !context.clientManager().isAlive() || !context.netDb().isInitialized()) { check(); Thread.sleep(25); }
        final int initialPeers = context.netDb().getAllRouters().size();
        if (Files.exists(state.resolve("p053-owned-public-peer-cache")) && initialPeers < 20)
            throw new IOException("Selected public peer cache did not initialize twenty routers");
        System.out.println("Owned fixture initialized peers=" + initialPeers + "; pinnedFetch=" + (initialPeers < 20));
        if (initialPeers < 20) {
            I2pReseedBootstrap.run(context, state.toFile(), I2pOwnedTlsFixture::check,
                    phase -> System.out.println("Owned fixture stage: " + phase), context.clock()::now,
                    context.netDb().reseedChecker()::requestReseed, budget, () -> {
                        final long fetchDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
                        final var open = new java.util.concurrent.atomic.AtomicBoolean(true);
                        final var timer = new Thread(() -> {
                            while (open.get() && System.nanoTime() < fetchDeadline)
                                try { Thread.sleep(25); } catch (InterruptedException ignored) { }
                            if (open.get()) Runtime.getRuntime().halt(94);
                        }, "owned-fixture-fetch-deadline");
                        timer.setDaemon(true); timer.start();
                        return new I2pCountedTlsChannel.FetchWindow() {
                            @Override public void check() throws IOException { I2pOwnedTlsFixture.check(); if (System.nanoTime() >= fetchDeadline) throw new IOException("Fixture fetch expired"); }
                            @Override public long remainingMs() throws IOException { check(); return Math.max(1, TimeUnit.NANOSECONDS.toMillis(fetchDeadline - System.nanoTime())); }
                            @Override public void closeAfterChannelClosure() { open.set(false); }
                        };
                    });
        }
        final var pool = new ThreadPoolExecutor(4, 4, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(16));
        // Debugger mode uses only the good TLS destination. Certificate-negative
        // checks retain the original three endpoints in ordinary fixture mode.
        final int endpointCount = debuggerNonce == null ? NAMES.length : 1;
        for (int i = 0; i < endpointCount; i++) {
            final int id = i;
            final var options = I2pRouterRuntime.sessionOptions(); options.setProperty("i2cp.dontPublishLeaseSet", "false");
            final net.i2p.client.streaming.I2PSocketManager manager;
            try (final var keys = Files.newInputStream(root.resolve(i + ".keys"))) {
                manager = I2PSocketManagerFactory.createDisconnectedManager(keys, null, 0, options, IncomingConnectionFilter.ALLOW);
            }
            manager.getSession().connect();
            final var destination = manager.getSession().getMyDestination();
            final var hash = destination.calculateHash();
            final long leasesDeadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(3);
            net.i2p.data.LeaseSet incoming;
            while (true) {
                check();
                final var database = context.clientNetDb(hash);
                incoming = database == null ? null : database.lookupLeaseSetLocally(hash);
                if (!manager.getSession().isClosed() && context.clientManager().shouldPublishLeaseSet(hash)
                        && incoming != null && incoming.getLeaseCount() > 0 && incoming.verifySignature()
                        && destination.equals(incoming.getDestination())
                        && incoming.getEarliestLeaseDate() - context.clock().now() > 60000) break;
                if (System.nanoTime() >= leasesDeadline) throw new IOException("Owned incoming lease readiness expired");
                Thread.sleep(100);
            }
            // Local incoming-tunnel/publication admission, not a remote publication ACK.
            // Only the later independent Android delivery proves public reachability.
            receipt(id, "incoming_leases_ready", incoming.getLeaseCount());
            final var tls = tls(i); final var listener = manager.getServerSocket(); listener.setSoTimeout(1000);
            final var thread = new Thread(() -> {
                try {
                    while (System.nanoTime() < deadline) {
                        final I2PSocket socket;
                        try { socket = listener.accept(); } catch (SocketTimeoutException waiting) { continue; }
                        synchronized (I2pOwnedTlsFixture.class) {
                            if (++connections > 64) { socket.reset(); throw new IOException("Owned fixture connection bound"); }
                        }
                        try { pool.execute(() -> respond(id, socket, tls)); }
                        catch (RejectedExecutionException full) { socket.reset(); }
                    }
                } catch (Exception failure) { try { receipt(id, "listener_refused", 0); } catch (IOException ignored) { } }
            }, "owned-i2p-fixture-accept-" + i); thread.start();
        }
        Files.writeString(root.resolve("ready"), debuggerNonce == null
                ? "three_owned_i2p_sessions\n" : "owned_debugger_i2p_session\n", StandardOpenOption.CREATE_NEW);
        System.out.println("Owned I2P TLS endpoint ready; lifetime is bounded to fifteen minutes.");
        while (true) { check(); Thread.sleep(250); }
    }

    private static SSLContext tls(int id) throws Exception {
        final var store = KeyStore.getInstance("PKCS12");
        try (final var input = Files.newInputStream(root.resolve(id + ".p12"))) { store.load(input, PASSWORD); }
        final var keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()); keys.init(store, PASSWORD);
        final var tls = SSLContext.getInstance("TLS"); tls.init(keys.getKeyManagers(), null, new SecureRandom()); return tls;
    }
    private static void respond(int id, I2PSocket socket, SSLContext tls) {
        try (socket) {
            check(); socket.setReadTimeout(10000);
            if (socket.getLocalPort() != 80 && socket.getLocalPort() != 443) return;
            receipt(id, socket.getLocalPort() == 443 ? "i2p_stream_443" : "i2p_stream_80", 0);
            try (final var transport = new StreamSocket(socket)) {
                if (socket.getLocalPort() == 443) {
                    try (final var secure = (SSLSocket) tls.getSocketFactory().createSocket(transport, "owned-fixture", 443, false)) {
                      try {
                        // Match the production stream inactivity window; the endpoint's
                        // independent lifetime/connection/body bounds still apply.
                        secure.setUseClientMode(false); secure.setSoTimeout(60000); secure.startHandshake();
                        receipt(id, "tls_handshake", 0); http(id, secure.getInputStream(), secure.getOutputStream());
                      } catch (Exception failure) {
                        socket.reset(); // Do not hide the original refusal behind TLS close_notify.
                        throw failure;
                      }
                    }
                } else http(id, transport.getInputStream(), transport.getOutputStream());
            }
        } catch (Exception refusal) { try { receipt(id, "stream_refused", 0); } catch (IOException ignored) { } }
    }
    private static void http(int id, InputStream input, OutputStream output) throws Exception {
        final var header = new ByteArrayOutputStream(); int state = 0;
        while (state != 4) {
            check(); int value = input.read(); if (value < 0 || header.size() >= 16384) throw new IOException("Fixture header bound");
            header.write(value); state = value == (state == 0 || state == 2 ? '\r' : '\n') ? state + 1 : value == '\r' ? 1 : 0;
        }
        final var lines = header.toString(StandardCharsets.ISO_8859_1).split("\r\n");
        final var request = lines[0].split(" "); if (request.length != 3) throw new IOException("Fixture request format");
        int length = 0; String webSocketKey = null;
        for (int i = 1; i < lines.length; i++) {
            int colon = lines[i].indexOf(':'); if (colon < 1) throw new IOException("Fixture header format");
            final var name = lines[i].substring(0, colon).toLowerCase(Locale.ROOT); final var value = lines[i].substring(colon + 1).trim();
            if (name.equals("content-length")) { length = Integer.parseInt(value); if (length < 0 || length > 65536) throw new IOException("Fixture body bound"); }
            if (name.equals("transfer-encoding")) throw new IOException("Fixture chunking not selected");
            if (name.equals("sec-websocket-key")) webSocketKey = value;
        }
        final var body = input.readNBytes(length); if (body.length != length) throw new EOFException();
        final var path = request[1];
        for (final String attempt : new String[]{"default", "declined", "drop", "step"}) {
            final String suffix="?nonce="+debuggerNonce+"&case="+attempt;
            if (id == 0 && debuggerNonce != null && path.equals("/debugger-form" + suffix)
                    && request[0].equals("GET") && length == 0) {
                final var content = ("<!doctype html><link rel=icon href='data:,'><title>pURL owned I2P TLS</title>"
                        + "<form method=post action='/debugger-form-echo" + suffix + "'>"
                        + "<input type=hidden name=value value='pURL-owned-fixture'>"
                        + "<input type=hidden name=attempt value='" + attempt + "'>"
                        + "<button style='display:block;width:100%;height:220px'>Send</button></form>").getBytes(StandardCharsets.UTF_8);
                response(output, 200, "Content-Type: text/html; charset=UTF-8\r\n", content);
                receipt(id, "debugger_form_"+attempt, 0); return;
            }
            if (id == 0 && debuggerNonce != null && path.equals("/debugger-form-echo" + suffix)
                    && request[0].equals("POST")) {
                final byte[] expected = ("value=pURL-owned-fixture&attempt="+attempt).getBytes(StandardCharsets.UTF_8);
                if (!java.util.Arrays.equals(expected, body)) {
                    response(output, 400, "", new byte[0]); receipt(id, "debugger_form_body_refused", body.length); return;
                }
                response(output, 200, "Content-Type: text/html; charset=UTF-8\r\n",
                        ("<!doctype html><link rel=icon href='data:,'><title>pURL owned I2P echo</title><pre>value=pURL-owned-fixture&amp;attempt="+attempt+"</pre>").getBytes(StandardCharsets.UTF_8));
                receipt(id, "debugger_form_body_" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(body)), body.length); return;
            }
        }
        if (id == 0 && debuggerNonce != null && request[0].equals("GET") && length == 0) {
            if (path.equals("/debugger?nonce=" + debuggerNonce)) { debuggerResponse(id, input, output); return; }
            if (path.equals("/debugger-resources?nonce=" + debuggerNonce)) { debuggerResponse(id, input, output, true); return; }
            if (path.equals("/debugger-release?nonce=" + debuggerNonce)) { releaseDebugger(id, output); return; }
            for (final String resource : new String[]{"a", "b"}) {
                if (path.equals("/debugger-style-" + resource + "?nonce=" + debuggerNonce)) {
                    response(output, 200, "Content-Type: text/css; charset=UTF-8\r\n",
                            ("p{color:" + (resource.equals("a") ? "#123456" : "#654321") + "}").getBytes(StandardCharsets.US_ASCII));
                    receipt(id, "debugger_style_" + resource, 0); return;
                }
            }
        }
        if (request[0].equals("OPTIONS")) {
            response(output, 200, "Access-Control-Allow-Methods: GET, POST, OPTIONS\r\nAccess-Control-Allow-Headers: *\r\n", new byte[0]);
            receipt(id, "options", 0); return;
        }
        if (path.equals("/ws") && request[0].equals("GET") && webSocketKey != null) {
            if (Base64.getDecoder().decode(webSocketKey).length != 16) throw new IOException("Fixture websocket key");
            final var accept = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((webSocketKey + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.US_ASCII)));
            output.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: " + accept + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII)); output.flush();
            receipt(id, "websocket_upgraded", 0);
            input.read(new byte[16]); output.write(new byte[]{(byte) 0x88, 0}); output.flush(); return;
        }
        final String text;
        if (path.equals("/redirect")) { response(output, 302, "Location: /final\r\n", new byte[0]); receipt(id, "redirect", 0); return; }
        if (path.equals("/form")) text = "<form method=post action=/echo><input type=hidden name=value value='pURL-owned-fixture'><button style='display:block;width:100%;height:220px'>Send</button></form>";
        else if (path.equals("/echo")) { text = "<pre>" + new String(body, StandardCharsets.UTF_8).replace("&", "&amp;").replace("<", "&lt;") + "</pre>"; receipt(id, "post_body_" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(body)), body.length); }
        else if (path.equals("/") || path.equals("/final")) text = "<p>Owned I2P TLS response</p>";
        else {
            response(output, 404, "", new byte[0]);
            final String observed = id == 0 && debuggerNonce != null && length == 0 && request[0].equals("GET")
                    ? path.equals("/favicon.ico") ? "debugger_favicon"
                    : path.matches("/debugger-capacity/(?:[0-9]|1[0-8])\\?nonce=" + debuggerNonce)
                            ? "debugger_capacity_path" : "other_path"
                    : "other_path";
            receipt(id, observed, 0); return;
        }
        final String title = path.equals("/echo") ? "pURL owned I2P echo" : path.equals("/final") ? "pURL owned I2P final" : "pURL owned I2P TLS";
        final var content = ("<!doctype html><link rel=icon href='data:,'><title>" + title + "</title>" + text).getBytes(StandardCharsets.UTF_8);
        response(output, 200, "Content-Type: text/html; charset=UTF-8\r\n", content);
        receipt(id, path.equals("/final") ? "final" : path.equals("/form") ? "form" : path.equals("/echo") ? "echo" : "main", body.length);
    }
    private static void releaseDebugger(int id, OutputStream output) throws Exception {
        final DebuggerHold hold;
        synchronized (DEBUGGER_LOCK) {
            hold = debuggerHold;
            if (hold != null && !hold.released) hold.released = true;
            else { throw new IOException("No current unreleased debugger body"); }
        }
        hold.release.countDown();
        response(output, 200, "Content-Type: text/plain\r\n", "released".getBytes(StandardCharsets.US_ASCII));
        receipt(id, "debugger_release", 0);
    }

    private static void debuggerResponse(int id, InputStream input, OutputStream output) throws Exception {
        debuggerResponse(id, input, output, false);
    }
    private static void debuggerResponse(int id, InputStream input, OutputStream output, boolean resources) throws Exception {
        final var hold = new DebuggerHold();
        synchronized (DEBUGGER_LOCK) {
            if (debuggerHold != null) throw new IOException("Owned debugger holder capacity");
            debuggerHold = hold;
        }
        final byte[] bytes = ("<!doctype html><link rel=icon href='data:,'><title>pURL owned I2P debugger</title>"
                + (resources ? "<link rel=stylesheet href='/debugger-style-a?nonce=" + debuggerNonce + "'>"
                        + "<link rel=stylesheet href='/debugger-style-b?nonce=" + debuggerNonce + "'>" : "")
                + "<p>Original explicitly released I2P response</p>").getBytes(StandardCharsets.UTF_8);
        try {
            chargeResponse(bytes.length);
            output.write(("HTTP/1.1 200 Fixture\r\nConnection: keep-alive\r\nCache-Control: no-store\r\n"
                    + "Content-Type: text/html; charset=UTF-8\r\nContent-Length: " + bytes.length + "\r\n\r\n")
                    .getBytes(StandardCharsets.US_ASCII));
            output.flush(); receipt(id, "debugger_headers_held", 0);
            final long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(90);
            while (!hold.release.await(25, TimeUnit.MILLISECONDS)) {
                check(); if (System.nanoTime() >= until) throw new IOException("Owned debugger hold deadline");
            }
            check(); output.write(bytes); output.flush(); receipt(id, "debugger_body_written", bytes.length);
            try {
                final int next = input.read();
                if (next == -1) receipt(id, "debugger_original_peer_eof", 0);
                else {
                    // The original response advertises keep-alive. A shared client may
                    // reuse it; dispatch exactly one next bounded request, whose ordinary
                    // response closes this connection. Never loop or discard its first byte.
                    check(); receipt(id, "debugger_reuse_attempt", 0);
                    http(id, new SequenceInputStream(new ByteArrayInputStream(new byte[]{(byte) next}), input), output);
                    receipt(id, "debugger_reused_response", 0);
                }
            } catch (SocketTimeoutException finiteKeepalive) { receipt(id, "debugger_keepalive_complete", 0); }
        } finally {
            synchronized (DEBUGGER_LOCK) {
                if (debuggerHold == hold) debuggerHold = null;
            }
            receipt(id, "debugger_holder_retired", 0);
        }
    }
    private static synchronized void chargeResponse(int bytes) throws IOException {
        responseBytes += bytes;
        if (responseBytes > 4 * 1024 * 1024) throw new IOException("Fixture aggregate response bound");
    }

    private static void response(OutputStream output, int code, String extra, byte[] body) throws IOException {
        chargeResponse(body.length);
        output.write(("HTTP/1.1 " + code + " Fixture\r\nConnection: close\r\nCache-Control: no-store\r\nAccess-Control-Allow-Origin: *\r\nContent-Length: " + body.length + "\r\n" + extra + "\r\n").getBytes(StandardCharsets.US_ASCII)); output.write(body); output.flush();
    }
    private static final class StreamSocket extends Socket {
        final I2PSocket stream;
        StreamSocket(I2PSocket stream) { this.stream = stream; }
        @Override public InputStream getInputStream() throws IOException { return stream.getInputStream(); }
        @Override public OutputStream getOutputStream() throws IOException { return stream.getOutputStream(); }
        @Override public boolean isConnected() { return true; }
        @Override public boolean isClosed() { return stream.isClosed(); }
        @Override public InetAddress getInetAddress() { return InetAddress.getLoopbackAddress(); }
        @Override public int getPort() { return stream.getPort(); }
        @Override public SocketAddress getRemoteSocketAddress() { return new InetSocketAddress(getInetAddress(), getPort()); }
        @Override public synchronized void setSoTimeout(int timeout) { stream.setReadTimeout(timeout); }
        @Override public synchronized int getSoTimeout() { return (int) stream.getReadTimeout(); }
        @Override public synchronized void close() throws IOException { stream.close(); }
    }
}
