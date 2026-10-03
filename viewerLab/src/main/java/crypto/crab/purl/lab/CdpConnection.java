package crypto.crab.purl.lab;

import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.os.Process;
import android.os.SystemClock;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** App-local prototype CDP transport. No TCP listener, forwarding port or page JS bridge. */
final class CdpConnection implements AutoCloseable {
    interface Events {
        void event(JSONObject message);
        void disconnected(String reason);
        void transportClosed(boolean completed, String diagnostic);
    }
    private static final int MAX_MESSAGE = 1024 * 1024;
    private static final int MAX_HEADERS = 16 * 1024;
    private final String socketName = "webview_devtools_remote_" + Process.myPid();
    private final Events events;
    private final AtomicBoolean closed = new AtomicBoolean();
    private final AtomicInteger nextId = new AtomicInteger();
    private final Map<Integer, CompletableFuture<JSONObject>> pending = new ConcurrentHashMap<>();
    private final ThreadPoolExecutor writer = new ThreadPoolExecutor(1, 1, 0,
            TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(256), runnable ->
            new Thread(runnable, "lab-cdp-writer"));
    private final ScheduledExecutorService deadlines = Executors.newSingleThreadScheduledExecutor(
            runnable -> new Thread(runnable, "lab-cdp-deadlines"));
    private final SecureRandom random = new SecureRandom();
    private volatile LocalSocket socket;
    private volatile OutputStream output;
    private volatile String startupPhase = "not started";
    private volatile String lastTargets = "not read";
    private volatile String lastDiscoveryError = "none";
    private final CountDownLatch readerExited = new CountDownLatch(1);
    private volatile boolean readerStarted;

    CdpConnection(Events events) { this.events = events; }

    /** Blocking startup; caller must run off the main thread. Exact unique blank target only. */
    void connect(String blankUrl) throws Exception {
        startupPhase = "discovering exact target " + blankUrl;
        long end = SystemClock.elapsedRealtime() + 10_000;
        String targetPath = null;
        Exception last = null;
        while (!closed.get() && SystemClock.elapsedRealtime() < end && targetPath == null) {
            try {
                JSONArray targets = new JSONArray(discover());
                lastTargets = summarizeTargets(targets);
                for (int i = 0; i < targets.length(); i++) {
                    JSONObject target = targets.getJSONObject(i);
                    if ("page".equals(target.optString("type"))
                            && blankUrl.equals(target.optString("url"))) {
                        URI uri = URI.create(target.getString("webSocketDebuggerUrl"));
                        String candidatePath = uri.getRawPath();
                        if (uri.getRawQuery() != null) candidatePath += "?" + uri.getRawQuery();
                        if (candidatePath == null || !candidatePath.startsWith("/devtools/page/")
                                || candidatePath.contains("\r") || candidatePath.contains("\n")) {
                            throw new IOException("Unexpected CDP target path");
                        }
                        targetPath = candidatePath;
                        break;
                    }
                }
            } catch (Exception error) { last = error; lastDiscoveryError = describe(error); }
            if (targetPath == null) Thread.sleep(100);
        }
        if (closed.get()) throw new IOException("CDP closed during discovery");
        if (targetPath == null) throw new IOException("Unique blank WebView target unavailable; "
                + startupDiagnostic(), last);
        startupPhase = "WebSocket handshake " + targetPath;
        LocalSocket connected = openSocket();
        byte[] nonce = new byte[16];
        random.nextBytes(nonce);
        String key = Base64.encodeToString(nonce, Base64.NO_WRAP);
        OutputStream out = connected.getOutputStream();
        out.write(("GET " + targetPath + " HTTP/1.1\r\nHost: localhost\r\n"
                + "Upgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Version: 13\r\n"
                + "Sec-WebSocket-Key: " + key + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        out.flush();
        InputStream in = connected.getInputStream();
        Headers headers = readHeaders(in);
        String expected = Base64.encodeToString(MessageDigest.getInstance("SHA-1").digest(
                (key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.US_ASCII)),
                Base64.NO_WRAP);
        if (!headers.status.startsWith("HTTP/1.1 101 ")
                || !expected.equals(headers.values.get("sec-websocket-accept"))
                || !"websocket".equalsIgnoreCase(headers.values.get("upgrade"))) {
            throw new IOException("CDP WebSocket upgrade rejected: " + headers.status);
        }
        connected.setSoTimeout(0); // Reader is interrupted by closing the socket, never by UI waits.
        output = out;
        if (closed.get()) throw new IOException("CDP closed during handshake");
        startupPhase = "WebSocket connected";
        readerStarted = true;
        new Thread(() -> readMessages(in), "lab-cdp-reader").start();
    }

    private LocalSocket openSocket() throws IOException {
        LocalSocket result = new LocalSocket();
        socket = result; // Publish before connect so cancellation can close a startup socket.
        if (closed.get()) { result.close(); throw new IOException("CDP closed"); }
        try {
            // LocalSocket.setSoTimeout does not create the native FD. Calling it before connect
            // fails with "socket not created" on AOSP, including the release-device provider.
            result.connect(new LocalSocketAddress(socketName, LocalSocketAddress.Namespace.ABSTRACT));
            result.setSoTimeout(2000);
            return result;
        } catch (IOException error) {
            result.close();
            throw error;
        }
    }

    String startupDiagnostic() {
        return "endpoint=" + socketName + " uid=" + Process.myUid()
                + " gid=" + android.system.Os.getgid() + " phase=" + startupPhase
                + " lastError=" + lastDiscoveryError + " targets=" + lastTargets;
    }

    /** Bounded lab-only metadata; never substitutes an arbitrary target for the unique marker. */
    private static String summarizeTargets(JSONArray targets) {
        StringBuilder result = new StringBuilder("count=").append(targets.length());
        for (int i = 0; i < Math.min(targets.length(), 8); i++) {
            JSONObject target = targets.optJSONObject(i);
            if (target == null) continue;
            result.append(" [id=").append(shortValue(target.optString("id")))
                    .append(" type=").append(shortValue(target.optString("type")))
                    .append(" url=").append(shortValue(target.optString("url")))
                    .append(" title=").append(shortValue(target.optString("title"))).append(']');
        }
        return result.toString();
    }

    private static String shortValue(String value) {
        String oneLine = value.replace('\r', ' ').replace('\n', ' ');
        return oneLine.length() <= 160 ? oneLine : oneLine.substring(0, 160) + "…";
    }

    static String describe(Throwable error) {
        StringBuilder result = new StringBuilder();
        for (int depth = 0; error != null && depth < 4; depth++, error = error.getCause()) {
            if (depth > 0) result.append(" <- ");
            result.append(error.getClass().getSimpleName()).append(": ").append(error.getMessage());
        }
        return result.length() <= 6000 ? result.toString() : result.substring(0, 6000);
    }

    private String discover() throws IOException {
        LocalSocket discovery = openSocket();
        try {
            discovery.getOutputStream().write(("GET /json/list HTTP/1.1\r\nHost: localhost\r\n"
                    + "Connection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            InputStream in = discovery.getInputStream();
            Headers headers = readHeaders(in);
            if (!headers.status.startsWith("HTTP/1.1 200 ")) {
                throw new IOException("CDP discovery rejected: " + headers.status);
            }
            if (headers.values.containsKey("transfer-encoding")) {
                throw new IOException("Unsupported CDP discovery transfer encoding");
            }
            String lengthText = headers.values.get("content-length");
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            if (lengthText != null) {
                int length;
                try { length = Integer.parseInt(lengthText); }
                catch (NumberFormatException e) { throw new IOException("Invalid CDP body length", e); }
                if (length < 0 || length > MAX_MESSAGE) throw new IOException("CDP discovery too large");
                bytes.write(readExactly(in, length));
            } else {
                int b;
                while ((b = in.read()) != -1) {
                    if (bytes.size() >= MAX_MESSAGE) throw new IOException("CDP discovery too large");
                    bytes.write(b);
                }
            }
            return bytes.toString(StandardCharsets.UTF_8.name());
        } finally { discovery.close(); }
    }

    CompletableFuture<JSONObject> command(String method, JSONObject parameters) {
        CompletableFuture<JSONObject> answer = new CompletableFuture<>();
        if (closed.get() || output == null) {
            answer.completeExceptionally(new IOException("CDP is not connected"));
            return answer;
        }
        int id = nextId.incrementAndGet();
        try {
            if (pending.size() >= 256) throw new IOException("CDP command limit reached");
            byte[] payload = new JSONObject().put("id", id).put("method", method)
                    .put("params", parameters).toString().getBytes(StandardCharsets.UTF_8);
            if (payload.length > MAX_MESSAGE) throw new IOException("CDP command too large");
            pending.put(id, answer);
            var timeout = deadlines.schedule(() -> {
                CompletableFuture<JSONObject> expired = pending.remove(id);
                if (expired != null) expired.completeExceptionally(new IOException(method + " timed out"));
            }, 5, TimeUnit.SECONDS);
            answer.whenComplete((value, error) -> timeout.cancel(false));
            writer.execute(() -> {
                if (closed.get() || !pending.containsKey(id)) return;
                try { writeFrame(1, payload); }
                catch (IOException error) { terminate("CDP write failed: " + error.getMessage()); }
            });
        } catch (Exception error) {
            pending.remove(id);
            answer.completeExceptionally(error);
        }
        return answer;
    }

    private void readMessages(InputStream in) {
        ByteArrayOutputStream fragmented = null;
        try {
            while (!closed.get()) {
                int first = required(in), second = required(in);
                boolean finished = (first & 128) != 0;
                int opcode = first & 15;
                if ((first & 112) != 0 || (second & 128) != 0) {
                    throw new IOException("Unsupported CDP WebSocket frame");
                }
                long length = second & 127;
                if (length == 126) length = ((long) required(in) << 8) | required(in);
                else if (length == 127) {
                    length = 0;
                    for (int i = 0; i < 8; i++) {
                        int b = required(in);
                        if (i < 4 && b != 0) throw new IOException("CDP frame too large");
                        length = (length << 8) | b;
                    }
                }
                if (length > MAX_MESSAGE) throw new IOException("CDP frame too large");
                if (opcode >= 8 && (!finished || length > 125)) throw new IOException("Invalid control frame");
                byte[] data = readExactly(in, (int) length);
                if (opcode == 8) throw new EOFException("Peer closed debugger");
                if (opcode == 9) {
                    writer.execute(() -> {
                        try { writeFrame(10, data); }
                        catch (IOException e) { terminate("CDP pong failed"); }
                    });
                    continue;
                }
                if (opcode == 10) continue;
                if (opcode == 1 && fragmented == null) fragmented = new ByteArrayOutputStream();
                else if (opcode != 0 || fragmented == null) throw new IOException("Unexpected CDP frame opcode");
                if (fragmented.size() + data.length > MAX_MESSAGE) throw new IOException("CDP message too large");
                fragmented.write(data);
                if (finished) {
                    JSONObject message = new JSONObject(fragmented.toString(StandardCharsets.UTF_8.name()));
                    fragmented = null;
                    if (message.has("id")) {
                        CompletableFuture<JSONObject> answer = pending.remove(message.getInt("id"));
                        if (answer != null) {
                            if (message.has("error")) answer.completeExceptionally(
                                    new IOException(message.getJSONObject("error").toString()));
                            else answer.complete(message.optJSONObject("result"));
                        }
                    } else events.event(message);
                }
            }
        } catch (Exception error) { terminate("CDP disconnected: " + error.getMessage()); }
        finally { readerExited.countDown(); }
    }

    /** Only called by the single writer worker, never by the UI or reader. */
    private void writeFrame(int opcode, byte[] bytes) throws IOException {
        OutputStream out = output;
        if (closed.get() || out == null) throw new IOException("CDP closed");
        ByteArrayOutputStream frame = new ByteArrayOutputStream(bytes.length + 14);
        frame.write(128 | opcode);
        if (bytes.length < 126) frame.write(128 | bytes.length);
        else if (bytes.length <= 65535) {
            frame.write(128 | 126); frame.write(bytes.length >>> 8); frame.write(bytes.length);
        } else {
            frame.write(128 | 127);
            for (int i = 7; i >= 0; i--) frame.write((int) ((long) bytes.length >>> (i * 8)));
        }
        byte[] mask = new byte[4];
        random.nextBytes(mask);
        frame.write(mask);
        for (int i = 0; i < bytes.length; i++) frame.write(bytes[i] ^ mask[i % 4]);
        out.write(frame.toByteArray());
        out.flush();
    }

    private static Headers readHeaders(InputStream in) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        int matched = 0;
        byte[] end = {13, 10, 13, 10};
        while (matched != 4) {
            int b = required(in);
            if (bytes.size() >= MAX_HEADERS) throw new IOException("CDP headers too large");
            bytes.write(b);
            matched = b == end[matched] ? matched + 1 : (b == 13 ? 1 : 0);
        }
        String[] lines = bytes.toString(StandardCharsets.US_ASCII.name()).split("\r\n");
        Headers result = new Headers(lines[0]);
        for (int i = 1; i < lines.length; i++) {
            int colon = lines[i].indexOf(':');
            if (colon > 0) result.values.put(lines[i].substring(0, colon).toLowerCase(Locale.ROOT),
                    lines[i].substring(colon + 1).trim());
        }
        return result;
    }

    private static int required(InputStream in) throws IOException {
        int value = in.read();
        if (value < 0) throw new EOFException("CDP socket EOF");
        return value;
    }

    private static byte[] readExactly(InputStream in, int length) throws IOException {
        byte[] bytes = new byte[length];
        int offset = 0;
        while (offset < length) {
            int count = in.read(bytes, offset, length - offset);
            if (count < 0) throw new EOFException("Truncated CDP message");
            offset += count;
        }
        return bytes;
    }

    private static final class Headers {
        final String status;
        final Map<String, String> values = new HashMap<>();
        Headers(String status) { this.status = status; }
    }

    private void terminate(String reason) {
        if (!closed.compareAndSet(false, true)) return;
        writer.shutdownNow();
        // Socket close and pending callbacks stay off the main thread, including explicit detach.
        deadlines.execute(() -> {
            LocalSocket current = socket;
            StringBuilder diagnostic = new StringBuilder();
            boolean socketClosed = current == null;
            if (current != null) {
                // LocalSocketImpl.close() only calls Os.close(fd). A concurrent native read can
                // retain the kernel socket reference after close returns. Explicit shutdown sends
                // EOF to the peer and wakes the reader before releasing our descriptor.
                try { current.shutdownOutput(); }
                catch (IOException error) { diagnostic.append(" shutdownOutput=").append(describe(error)); }
                try { current.shutdownInput(); }
                catch (IOException error) { diagnostic.append(" shutdownInput=").append(describe(error)); }
                try { current.close(); socketClosed = true; }
                catch (IOException error) { diagnostic.append(" close=").append(describe(error)); }
            }
            boolean readerStopped = !readerStarted;
            boolean writerStopped = false;
            try {
                if (readerStarted) readerStopped = readerExited.await(1, TimeUnit.SECONDS);
                writerStopped = writer.awaitTermination(1, TimeUnit.SECONDS);
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                diagnostic.append(" interrupted while checking worker exit");
            }
            IOException error = new IOException(reason);
            for (var answer : pending.values()) answer.completeExceptionally(error);
            pending.clear();
            events.disconnected(reason);
            events.transportClosed(socketClosed && readerStopped && writerStopped,
                    "socket_close_completed=" + socketClosed + " reader_exited=" + readerStopped
                            + " writer_exited=" + writerStopped + diagnostic);
        });
        deadlines.shutdown();
    }

    @Override public void close() { terminate("CDP connection closed"); }
}
