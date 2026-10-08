package crypto.crab.app.purl.hiddenroutes;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** One loopback-only HTTP/form/WebSocket fixture, bounded to four concurrent sockets. */
final class HiddenRouteFixture implements AutoCloseable {
    final AtomicInteger page = new AtomicInteger(), post = new AtomicInteger(), websocket = new AtomicInteger();
    final AtomicInteger redirect = new AtomicInteger(), image = new AtomicInteger();
    final AtomicReference<Throwable> failure = new AtomicReference<>();
    private final Object lock = new Object();
    private final Set<Socket> sockets = new HashSet<>();
    private final ServerSocket listener = new ServerSocket();
    private final ThreadPoolExecutor workers = new ThreadPoolExecutor(4, 4, 0, TimeUnit.MILLISECONDS,
            new SynchronousQueue<>(), r -> daemon(r, "p045-http"), new ThreadPoolExecutor.AbortPolicy());
    private final ScheduledExecutorService deadlines = Executors.newSingleThreadScheduledExecutor(r -> daemon(r, "p045-http-deadline"));
    private final Thread acceptor;
    private volatile boolean closed;
    private static final byte[] PIXEL = Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+ip1sAAAAASUVORK5CYII=");

    HiddenRouteFixture() throws IOException {
        listener.bind(new InetSocketAddress(InetAddress.getByAddress(new byte[]{127, 0, 0, 1}), 0), 4);
        acceptor = daemon(this::accept, "p045-http-accept"); acceptor.start();
    }
    int port() { return listener.getLocalPort(); }
    private static Thread daemon(final Runnable runnable, final String name) {
        final var thread = new Thread(runnable, name); thread.setDaemon(true); return thread;
    }
    private void accept() {
        while (!closed) {
            Socket socket = null;
            try {
                socket = listener.accept();
                final Socket accepted = socket;
                synchronized (lock) {
                    if (closed || sockets.size() >= 4) { socket.close(); continue; }
                    sockets.add(socket);
                }
                final var timer = deadlines.schedule(() -> closeSocket(accepted), 5, TimeUnit.SECONDS);
                try { workers.execute(() -> {
                    try { handle(accepted); }
                    catch (Exception failed) { if (!closed) failure.compareAndSet(null, failed); }
                    finally { timer.cancel(false); closeSocket(accepted); synchronized (lock) { sockets.remove(accepted); } }
                }); }
                catch (java.util.concurrent.RejectedExecutionException rejected) {
                    timer.cancel(false); closeSocket(accepted); synchronized (lock) { sockets.remove(accepted); }
                }
            } catch (IOException acceptFailure) {
                closeSocket(socket); if (!closed) { failure.compareAndSet(null, acceptFailure); close(); }
            }
        }
    }
    private void handle(final Socket socket) throws Exception {
        socket.setSoTimeout(3000);
        final var in = socket.getInputStream();
        final String header = header(in);
        final String[] lines = header.split("\r\n");
        final String[] first = lines[0].split(" ");
        if (first.length != 3) throw new IOException("Invalid fixture request line");
        final var headers = new HashMap<String, String>();
        for (int i = 1; i < lines.length; i++) {
            final int colon = lines[i].indexOf(':');
            if (colon > 0) headers.put(lines[i].substring(0, colon).toLowerCase(Locale.ROOT), lines[i].substring(colon + 1).trim());
        }
        if (!(HiddenRouteDiagnosticActivity.HOST + ":" + port()).equals(headers.get("host")))
            throw new IOException("Unexpected synthetic Host");
        final int bodyLength = Integer.parseInt(headers.getOrDefault("content-length", "0"));
        if (bodyLength < 0 || bodyLength > 512 || headers.containsKey("transfer-encoding")) throw new IOException("Unbounded fixture body");
        final byte[] body = read(in, bodyLength);
        if ("GET".equals(first[0]) && "/page".equals(first[1])) { page.incrementAndGet(); html(socket, "page-ready"); }
        else if ("POST".equals(first[0]) && "/post".equals(first[1])) {
            if (!"q=fixture+value".equals(new String(body, StandardCharsets.US_ASCII))) throw new IOException("Native form wire bytes differ");
            post.incrementAndGet(); html(socket, "form-ready");
        } else if ("GET".equals(first[0]) && "/pixel".equals(first[1])) {
            image.incrementAndGet(); response(socket, "200 OK", "Content-Type: image/png\r\n", PIXEL);
        } else if ("GET".equals(first[0]) && "/redirect".equals(first[1])) {
            redirect.incrementAndGet(); response(socket, "303 See Other", "Location: http://" + HiddenRouteDiagnosticActivity.DENIED + ":" + port() + "/deny\r\n", new byte[0]);
        } else if ("GET".equals(first[0]) && "/ws".equals(first[1])) {
            if (!"websocket".equalsIgnoreCase(headers.get("upgrade"))) throw new IOException("Missing WebSocket upgrade");
            final String key = headers.get("sec-websocket-key");
            if (key == null || key.length() > 64) throw new IOException("Invalid fixture WebSocket key");
            final String accept = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1")
                    .digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.US_ASCII)));
            socket.getOutputStream().write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: " + accept + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            final int opcode = octet(in), length = octet(in);
            if (opcode != 129 || length != (128 | 4)) throw new IOException("Only bounded masked text fixture frame");
            final byte[] mask = read(in, 4), message = read(in, 4);
            for (int i = 0; i < 4; i++) message[i] ^= mask[i % 4];
            if (!"ping".equals(new String(message, StandardCharsets.US_ASCII))) throw new IOException("WebSocket positive payload mismatch");
            final byte[] ack = "p045-ack".getBytes(StandardCharsets.US_ASCII);
            socket.getOutputStream().write(new byte[]{(byte) 129, (byte) ack.length}); socket.getOutputStream().write(ack);
            websocket.incrementAndGet();
        } else response(socket, "404 Not Found", "", new byte[0]);
    }
    private static int octet(final InputStream input) throws IOException {
        final int value = input.read(); if (value < 0) throw new EOFException(); return value;
    }
    private static byte[] read(final InputStream input, final int length) throws IOException {
        final byte[] bytes = new byte[length]; int offset = 0;
        while (offset < length) { final int count = input.read(bytes, offset, length - offset);
            if (count < 0) throw new EOFException(); offset += count; } return bytes;
    }
    private static String header(final InputStream input) throws IOException {
        final var bytes = new ByteArrayOutputStream(); int state = 0;
        for (int i = 0; i < 8192; i++) {
            final int b = octet(input); bytes.write(b);
            state = (state == 0 && b == 13) ? 1 : (state == 1 && b == 10) ? 2
                    : (state == 2 && b == 13) ? 3 : (state == 3 && b == 10) ? 4 : (b == 13 ? 1 : 0);
            if (state == 4) return bytes.toString(StandardCharsets.US_ASCII.name());
        }
        throw new IOException("Fixture header limit");
    }
    private void html(final Socket socket, final String title) throws IOException {
        final String html = "<!doctype html><title>" + title + "</title><form method='post' action='/post'><input name='q' value='fixture value'></form>";
        response(socket, "200 OK", "Content-Type: text/html; charset=utf-8\r\n", html.getBytes(StandardCharsets.UTF_8));
    }
    private static void response(final Socket socket, final String status, final String headers, final byte[] body) throws IOException {
        socket.getOutputStream().write(("HTTP/1.1 " + status + "\r\n" + headers + "Cache-Control: no-store\r\nConnection: close\r\nContent-Length: " + body.length + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        socket.getOutputStream().write(body);
    }
    private static void closeSocket(final Socket socket) {
        if (socket != null) try { socket.close(); } catch (IOException ignored) { }
    }
    @Override public void close() {
        synchronized (lock) {
            if (closed) return; closed = true;
            try { listener.close(); } catch (IOException ignored) { }
            for (final var socket : sockets) closeSocket(socket);
        }
        workers.shutdownNow(); deadlines.shutdownNow();
    }
    boolean awaitStopped() throws InterruptedException {
        acceptor.join(2000);
        return !acceptor.isAlive() && workers.awaitTermination(2, TimeUnit.SECONDS)
                && deadlines.awaitTermination(2, TimeUnit.SECONDS);
    }
}
