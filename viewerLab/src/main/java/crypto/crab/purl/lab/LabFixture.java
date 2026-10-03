package crypto.crab.purl.lab;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.EOFException;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** HTTP-only synthetic loopback fixture; no TLS, cookie-contract or native Tor coverage. */
public final class LabFixture implements Closeable {
    private static final int MAX_BODY = 64 * 1024;
    private static final int MAX_HEADERS = 16 * 1024;
    private static final int SOCKET_TIMEOUT_MS = 15000;
    private static final int MAX_RECEIPTS = 4096;

    public static final class Receipt {
        public final String method;
        /** Raw HTTP request target, including any query string. */
        public final String path;
        public final String body;
        public final boolean proxied;
        public final byte[] bodyBytes;
        /** Lowercase names; duplicate header values are comma-separated. */
        public final Map<String, String> headers;

        private Receipt(String method, String path, byte[] bytes, boolean proxied,
                        Map<String, String> headers) {
            this.method = method;
            this.path = path;
            this.bodyBytes = bytes.clone();
            this.body = new String(bytes, StandardCharsets.UTF_8);
            this.proxied = proxied;
            this.headers = Collections.unmodifiableMap(new LinkedHashMap<>(headers));
        }
    }

    /** Synchronize on this list during iteration, or take a copy with toArray(). */
    public final List<Receipt> receipts = Collections.synchronizedList(new ArrayList<>());
    private final Set<Socket> sockets = ConcurrentHashMap.newKeySet();
    private final List<ServerSocket> servers = new ArrayList<>();
    private final List<Thread> acceptors = new ArrayList<>();
    private final AtomicInteger threadIds = new AtomicInteger();
    private final ThreadPoolExecutor workers = new ThreadPoolExecutor(16, 16,
            0L, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(48), runnable -> {
                Thread thread = new Thread(runnable, "viewer-lab-io-" + threadIds.incrementAndGet());
                thread.setDaemon(true);
                return thread;
            });
    private ServerSocket directServer;
    private ServerSocket alternateServer;
    private ServerSocket proxiedServer;
    private ServerSocket socksServer;
    private int unavailablePort;
    private final boolean proxyOnlyHost;
    private volatile boolean closed;

    public LabFixture() throws IOException { this(false); }

    public LabFixture(boolean proxyOnlyHost) throws IOException {
        this.proxyOnlyHost = proxyOnlyHost;
        try {
            directServer = bind();
            alternateServer = bind();
            proxiedServer = bind();
            socksServer = bind();
            // A just-released ephemeral port: callers must measure refusal, not assume reservation.
            try (ServerSocket unavailable = new ServerSocket(0, 1,
                    InetAddress.getByName("127.0.0.1"))) {
                unavailablePort = unavailable.getLocalPort();
            }
            accept(directServer, socket -> serveHttp(socket, false));
            accept(alternateServer, socket -> serveHttp(socket, false));
            accept(proxiedServer, socket -> serveHttp(socket, true));
            accept(socksServer, this::serveSocks);
        } catch (IOException | RuntimeException error) {
            close();
            throw error;
        }
    }

    public String home() { return url("/"); }
    public String url(String path) {
        return fixtureUrl(proxyOnlyHost ? "lab.invalid" : "127.0.0.1",
                directServer.getLocalPort(), path);
    }
    /** A different synthetic host, mapped only by this fixture's SOCKS endpoint. */
    public String crossUrl(String path) {
        return fixtureUrl("other.invalid", directServer.getLocalPort(), path);
    }
    /** The primary synthetic host on a separately reserved fixture port. */
    public String alternateUrl(String path) {
        return fixtureUrl("lab.invalid", alternateServer.getLocalPort(), path);
    }
    private static String fixtureUrl(String host, int port, String path) {
        if (path == null || !path.startsWith("/") || path.startsWith("//")) {
            throw new IllegalArgumentException("Expected a relative fixture path beginning with /");
        }
        return "http://" + host + ":" + port + path;
    }
    public int proxyPort() { return socksServer.getLocalPort(); }
    public int unavailablePort() { return unavailablePort; }

    private ServerSocket bind() throws IOException {
        ServerSocket server = new ServerSocket(0, 32, InetAddress.getByName("127.0.0.1"));
        servers.add(server);
        return server;
    }

    private interface SocketWork { void run(Socket socket) throws IOException; }

    private void accept(ServerSocket server, SocketWork work) {
        Thread thread = new Thread(() -> {
            while (!closed) {
                try {
                    Socket socket = server.accept();
                    socket.setSoTimeout(SOCKET_TIMEOUT_MS);
                    sockets.add(socket);
                    if (closed) {
                        release(socket);
                        break;
                    }
                    try {
                        workers.execute(() -> {
                            try { work.run(socket); }
                            catch (IOException ignored) { /* Cancellation/timeouts are fixture outcomes. */ }
                            finally { release(socket); }
                        });
                    } catch (RejectedExecutionException full) { release(socket); }
                } catch (IOException stopped) { break; }
            }
        }, "viewer-lab-accept-" + server.getLocalPort());
        thread.setDaemon(true);
        acceptors.add(thread);
        thread.start();
    }

    private void serveHttp(Socket socket, boolean proxied) throws IOException {
        InputStream input = socket.getInputStream();
        String headerBlock = readHeaders(input);
        String[] lines = headerBlock.split("\r\n");
        String[] start = lines[0].split(" ", 3);
        if (start.length != 3) {
            respond(socket, 400, "Bad Request", "text/plain", "Malformed request", "");
            return;
        }
        Map<String, String> headers = new LinkedHashMap<>();
        for (int i = 1; i < lines.length; i++) {
            int colon = lines[i].indexOf(':');
            if (colon <= 0) continue;
            String name = lines[i].substring(0, colon).trim().toLowerCase(Locale.ROOT);
            String value = lines[i].substring(colon + 1).trim();
            headers.merge(name, value, (a, b) -> a + ", " + b);
        }
        int length;
        try { length = Integer.parseInt(headers.getOrDefault("content-length", "0")); }
        catch (NumberFormatException invalid) { length = -1; }
        if (length < 0 || length > MAX_BODY || headers.containsKey("transfer-encoding")) {
            respond(socket, 400, "Bad Request", "text/plain",
                    "Fixture accepts Content-Length bodies up to 64 KiB only", "");
            return;
        }
        byte[] body = readExactly(input, length);
        Receipt receipt = new Receipt(start[0], start[1], body, proxied, headers);
        synchronized (receipts) {
            if (receipts.size() == MAX_RECEIPTS) receipts.remove(0);
            receipts.add(receipt);
        }
        String path = receipt.path.split("\\?", 2)[0];
        switch (path) {
            case "/":
                respondHtml(socket, "lab-home", "<h1>Viewer lab fixture</h1>"
                        + "<form id='form' method='POST' action='/post'>"
                        + "<input name='value' value='fixture-post'>"
                        + "<button id='submit' type='submit'>Submit POST</button></form>"
                        + "<p><a href='/get'>GET</a> <a href='/redirect'>Redirect</a></p>"
                        + "<button id='parallel' onclick=\"Promise.all([fetch('/parallel?a=1'),"
                        + "fetch('/parallel?a=2')]).then(()=>document.title='lab-parallel')\">"
                        + "Parallel fetch</button>"
                        + "<button id='post-parallel' onclick=\"fetch('/post',{method:'POST',body:'first'}).catch(()=>{});"
                        + "fetch('/post',{method:'POST',body:'second'}).catch(()=>{})\">Parallel POST</button>");
                break;
            case "/fit/form":
                respondHtml(socket, "fit-form", "<form id='form' method='POST' action='/post'>"
                        + "<input name='value' value='fixture-post'><input value='unnamed-must-not-send'>"
                        + "<input name='empty' value=''><button type='submit'>Submit</button></form>");
                break;
            case "/fit/archive":
                respondHtml(socket, "fit-archive", "<h1>pURL archive fixture</h1>"
                        + "<img src='/fit/archive.svg' width='240' height='80' alt='archive resource'>"
                        + "<script>fetch('/fit/archive-ping').catch(()=>{});</script>");
                break;
            case "/fit/archive.svg":
                respond(socket, 200, "OK", "image/svg+xml",
                        "<svg xmlns='http://www.w3.org/2000/svg' width='240' height='80'>"
                                + "<rect width='240' height='80' fill='#11cb77'/></svg>", "");
                break;
            case "/fit/archive-ping":
                respond(socket, 200, "OK", "text/plain", "online script ran", "");
                break;
            case "/get": respondHtml(socket, "lab-get", "<h1>GET received</h1>"); break;
            case "/post": respondHtml(socket, "lab-post", "<h1>POST received</h1><pre>"
                    + escape(receipt.body) + "</pre>"); break;
            case "/redirect":
                respond(socket, 302, "Found", "text/plain", "Redirecting",
                        "Location: /final\r\nReferrer-Policy: no-referrer\r\n");
                break;
            case "/final": respondHtml(socket, "lab-final", "<h1>Final destination</h1>"
                    + "<script>document.title='lab-final:'+location.pathname;</script>"); break;
            case "/parallel": respond(socket, 200, "OK", "text/plain", "parallel", ""); break;
            case "/cookie/source":
                respondHtml(socket, "lab-cookie-source", "<h1>Cookie fixture source</h1>"
                        + "<a href='/cookie/same-start'>Same origin</a> "
                        + "<a href='/cookie/cross-start'>Cross origin and back</a> "
                        + "<a href='/cookie/cross-stop'>Cross origin</a> "
                        + "<a href='/cookie/port-start'>Other port</a> "
                        + "<a href='/cookie/expire-start'>Expire cookie</a>"
                        + "<button id='cookie-resource' onclick=\"fetch('/cookie/resource')"
                        + ".then(()=>document.title='resource-delivered').catch(()=>{})\">Fetch resource</button>");
                break;
            case "/cookie/same-start":
                respond(socket, 302, "Found", "text/plain", "Redirecting",
                        "Location: /cookie/same-final\r\n"
                                + "Set-Cookie: issued=one; Path=/cookie/; HttpOnly; SameSite=Lax\r\n"
                                + "Set-Cookie: issuedTwo=two; Path=/cookie/; HttpOnly; SameSite=Lax\r\n"
                                + "Referrer-Policy: no-referrer\r\n");
                break;
            case "/cookie/cross-start":
                respond(socket, 302, "Found", "text/plain", "Redirecting",
                        "Location: " + crossUrl("/cookie/cross-mid") + "\r\n"
                                + "Set-Cookie: initial=ok; Path=/cookie/; HttpOnly\r\n"
                                + "Referrer-Policy: no-referrer\r\n");
                break;
            case "/cookie/cross-mid":
                respond(socket, 302, "Found", "text/plain", "Redirecting",
                        "Location: " + url("/cookie/back-final") + "\r\n"
                                + "Set-Cookie: crossIssued=blocked; Path=/cookie/; HttpOnly\r\n");
                break;
            case "/cookie/cross-stop":
                respond(socket, 302, "Found", "text/plain", "Redirecting",
                        "Location: " + crossUrl("/cookie/cross-final") + "\r\n"
                                + "Referrer-Policy: no-referrer\r\n");
                break;
            case "/cookie/port-start":
                respond(socket, 302, "Found", "text/plain", "Redirecting",
                        "Location: " + alternateUrl("/cookie/port-final") + "\r\n"
                                + "Set-Cookie: initial=ok; Path=/cookie/; HttpOnly\r\n"
                                + "Referrer-Policy: no-referrer\r\n");
                break;
            case "/cookie/expire-start":
                respond(socket, 302, "Found", "text/plain", "Redirecting",
                        "Location: /cookie/same-final\r\n"
                                + "Set-Cookie: expired=; Max-Age=0; Path=/cookie/\r\n");
                break;
            case "/cookie/resource":
                respond(socket, 200, "OK", "text/plain", "cookie resource",
                        "Set-Cookie: resourceIssued=blocked; Path=/cookie/; HttpOnly\r\n");
                break;
            case "/cookie/same-final":
            case "/cookie/back-final":
            case "/cookie/cross-final":
            case "/cookie/port-final":
                respondHtml(socket, "lab-cookie-" + path.substring(path.lastIndexOf('/') + 1),
                        "<h1>Cookie fixture destination</h1><p>Cookie:</p><pre id='cookie'>"
                                + escape(receipt.headers.getOrDefault("cookie", ""))
                                + "</pre><p>Referer:</p><pre id='referer'>"
                                + escape(receipt.headers.getOrDefault("referer", "")) + "</pre>");
                break;
            case "/favicon.ico": respond(socket, 204, "No Content", "text/plain", "", ""); break;
            default: respond(socket, 404, "Not Found", "text/plain", "Unknown fixture path", "");
        }
    }

    private static void respondHtml(Socket socket, String title, String content) throws IOException {
        respond(socket, 200, "OK", "text/html", "<!doctype html><html><head>"
                + "<meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'><title>" + title + "</title></head><body>"
                + content + "</body></html>", "");
    }

    private static void respond(Socket socket, int code, String reason, String mime, String body,
                                String extraHeaders) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        String head = "HTTP/1.1 " + code + " " + reason + "\r\nContent-Type: " + mime
                + "; charset=utf-8\r\nContent-Length: " + bytes.length
                + "\r\nConnection: close\r\nCache-Control: no-store\r\n" + extraHeaders + "\r\n";
        OutputStream output = socket.getOutputStream();
        output.write(head.getBytes(StandardCharsets.US_ASCII));
        output.write(bytes);
        output.flush();
    }

    private void serveSocks(Socket client) throws IOException {
        InputStream input = client.getInputStream();
        OutputStream output = client.getOutputStream();
        if (readByte(input) != 5) return;
        byte[] methods = readExactly(input, readByte(input));
        boolean noAuth = false;
        for (byte method : methods) if (method == 0) noAuth = true;
        output.write(new byte[]{5, (byte) (noAuth ? 0 : 255)});
        output.flush();
        if (!noAuth || readByte(input) != 5) return;
        int command = readByte(input);
        if (readByte(input) != 0) return;
        int addressType = readByte(input);
        String host;
        if (addressType == 1) {
            byte[] bytes = readExactly(input, 4);
            host = (bytes[0] & 255) + "." + (bytes[1] & 255) + "."
                    + (bytes[2] & 255) + "." + (bytes[3] & 255);
        } else if (addressType == 3) {
            host = new String(readExactly(input, readByte(input)), StandardCharsets.US_ASCII);
        } else {
            socksReply(output, 8);
            return;
        }
        int port = (readByte(input) << 8) | readByte(input);
        if (command != 1 || (port != directServer.getLocalPort()
                && port != alternateServer.getLocalPort())
                || !("127.0.0.1".equals(host) || "localhost".equalsIgnoreCase(host)
                || "lab.invalid".equalsIgnoreCase(host) || "other.invalid".equalsIgnoreCase(host))) {
            socksReply(output, 2);
            return;
        }
        // Strict mapping, no DNS or external destination connection is possible here.
        Socket upstream = new Socket();
        sockets.add(upstream);
        try {
            if (closed) return;
            upstream.connect(new InetSocketAddress("127.0.0.1", proxiedServer.getLocalPort()), 3000);
            upstream.setSoTimeout(SOCKET_TIMEOUT_MS);
            socksReply(output, 0);
            try {
                workers.execute(() -> {
                    try { copy(input, upstream.getOutputStream()); }
                    catch (IOException ignored) { }
                    finally { try { upstream.shutdownOutput(); } catch (IOException ignored) { } }
                });
            } catch (RejectedExecutionException full) { return; }
            copy(upstream.getInputStream(), output);
        } finally { release(upstream); }
    }

    private static void socksReply(OutputStream output, int code) throws IOException {
        output.write(new byte[]{5, (byte) code, 0, 1, 127, 0, 0, 1, 0, 0});
        output.flush();
    }
    private static void copy(InputStream input, OutputStream output) throws IOException {
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) {
            output.write(buffer, 0, count);
            output.flush();
        }
    }
    private static int readByte(InputStream input) throws IOException {
        int value = input.read();
        if (value < 0) throw new EOFException();
        return value;
    }
    private static byte[] readExactly(InputStream input, int size) throws IOException {
        byte[] bytes = new byte[size];
        int offset = 0;
        while (offset < size) {
            int count = input.read(bytes, offset, size - offset);
            if (count < 0) throw new EOFException();
            offset += count;
        }
        return bytes;
    }
    private static String readHeaders(InputStream input) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        int tail = 0;
        while (bytes.size() < MAX_HEADERS) {
            int value = readByte(input);
            bytes.write(value);
            tail = (tail << 8) | value;
            if (tail == 0x0d0a0d0a) return bytes.toString(StandardCharsets.US_ASCII.name());
        }
        throw new IOException("Fixture header limit exceeded");
    }
    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
    private void release(Socket socket) {
        sockets.remove(socket);
        try { socket.close(); } catch (IOException ignored) { }
    }
    @Override public void close() {
        if (closed) return;
        closed = true;
        for (ServerSocket server : servers) {
            try { server.close(); } catch (IOException ignored) { }
        }
        for (Socket socket : sockets) release(socket);
        workers.shutdownNow();
        for (Thread acceptor : acceptors) acceptor.interrupt();
    }
}
