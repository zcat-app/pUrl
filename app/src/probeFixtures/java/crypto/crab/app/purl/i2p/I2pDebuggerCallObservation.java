package crypto.crab.app.purl.i2p;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.util.ArrayList;
import java.util.concurrent.TimeUnit;
import okhttp3.Call;
import okhttp3.Connection;
import okhttp3.EventListener;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;

/** Test-only, bounded original-Call observations. Never transport or retirement authority. */
public final class I2pDebuggerCallObservation {
    private final ArrayList<Attempt> attempts = new ArrayList<>();
    private boolean overflow;
    private String frozen;

    /** Attach in an application interceptor before connect; retain the client's existing listener. */
    public Attempt observe(Call call) {
        final Attempt attempt;
        synchronized (this) {
            for (final var existing : attempts) if (existing.call == call) return existing;
            if (attempts.size() == 16) { overflow = true; return null; }
            attempt = new Attempt(call, attempts.size() + 1);
            attempts.add(attempt);
        }
        call.addEventListener(attempt);
        return attempt;
    }

    public synchronized String snapshot() {
        final var text = new StringBuilder("calls=").append(attempts.size()).append(",overflow=").append(overflow);
        for (final var attempt : attempts) text.append(';').append(attempt.snapshot());
        return text.toString();
    }

    /** Capture before Activity/fixture cleanup. Subsequent cancellations cannot rewrite this receipt. */
    public synchronized String freeze() {
        if (frozen == null) frozen = snapshot();
        return frozen;
    }

    public static final class Attempt extends EventListener {
        private final Call call;
        private final int ordinal;
        private final long attachedAt = System.nanoTime();
        private String phase = "attached", connectFailure = "none", callFailure = "none", interceptorFailure = "none";
        private String connectMessageKind = "NONE";
        private int connects, secureStarts, acquired, requests, responses, status;
        private boolean ended, failed;

        private Attempt(Call call, int ordinal) { this.call = call; this.ordinal = ordinal; }
        @Override public synchronized void connectStart(Call actual, InetSocketAddress address, Proxy proxy) {
            if (actual == call) { connects = increment(connects); phase = "connect_start"; }
        }
        @Override public synchronized void secureConnectStart(Call actual) {
            if (actual == call) { secureStarts = increment(secureStarts); phase = "tls_start"; }
        }
        @Override public synchronized void connectFailed(Call actual, InetSocketAddress address, Proxy proxy,
                Protocol protocol, IOException error) {
            if (actual == call) { connectFailure = classes(error); connectMessageKind = messageKind(error); phase = "connect_failed"; }
        }
        @Override public synchronized void connectionAcquired(Call actual, Connection connection) {
            if (actual == call) { acquired = increment(acquired); phase = "connection_acquired"; }
        }
        @Override public synchronized void requestHeadersEnd(Call actual, Request request) {
            if (actual == call) { requests = increment(requests); phase = "request_headers_end"; }
        }
        @Override public synchronized void responseHeadersEnd(Call actual, Response response) {
            if (actual == call) { responses = increment(responses); status = response.code(); phase = "response_headers_end"; }
        }
        @Override public synchronized void callEnd(Call actual) {
            if (actual == call) { ended = true; phase = "call_end"; }
        }
        @Override public synchronized void callFailed(Call actual, IOException error) {
            if (actual == call) { failed = true; callFailure = classes(error); phase = "call_failed"; }
        }
        public synchronized void interceptorFailed(IOException error) {
            interceptorFailure = classes(error); phase = "interceptor_failed";
        }
        private synchronized String snapshot() {
            return "call" + ordinal + "[phase=" + phase + ",ageMs="
                    + TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - attachedAt)
                    + ",connects=" + connects + ",tlsStarts=" + secureStarts + ",acquired=" + acquired
                    + ",requests=" + requests + ",responses=" + responses + ",status=" + status
                    + ",ended=" + ended + ",failed=" + failed + ",cancelled=" + call.isCanceled()
                    + ",connectFailure=" + connectFailure + ",callFailure=" + callFailure
                    + ",interceptorFailure=" + interceptorFailure + ",connectMessageKind=" + connectMessageKind + ']';
        }
        /** Fixed diagnostic labels only: never copy an exception's message, URL or endpoint. */
        private static String messageKind(IOException error) {
            if (error == null) return "OTHER";
            if (error instanceof java.net.SocketTimeoutException) return "TIMEOUT";
            final String raw = error.getMessage();
            if (raw == null) return "OTHER";
            final String message = raw.substring(0, Math.min(raw.length(), 256));
            final String lower = message.toLowerCase(java.util.Locale.ROOT);
            if (message.contains("SOCKS")) {
                if (lower.contains("unreachable")) return "SOCKS_UNREACHABLE";
                if (lower.contains("refused")) return "SOCKS_REFUSED";
                return "SOCKS_OTHER";
            }
            if (error instanceof java.net.SocketException) {
                if (lower.contains("closed")) return "SOCKET_CLOSED";
                if (lower.contains("reset")) return "SOCKET_RESET";
            }
            return "OTHER";
        }
        private static int increment(int value) { return Math.min(10000, value + 1); }
        private static String classes(Throwable error) {
            final var result = new StringBuilder();
            for (int depth = 0; error != null && depth < 3; depth++) {
                if (depth != 0) result.append('/');
                final String name = error.getClass().getName();
                result.append(name, 0, Math.min(name.length(), 96));
                error = error.getCause();
            }
            return result.toString();
        }
    }
}
