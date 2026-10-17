package crypto.crab.app.purl.i2p;

import java.io.IOException;
import java.util.Objects;
import java.util.function.LongSupplier;

/** Single fetch registration consumed by the existing private process watchdog.
 * This owns a clock/registration only, not physical retirement or network admission. */
final class I2pFetchWatchdogSlot {
    private final LongSupplier elapsedMs, generationDeadline;
    private volatile Window active;
    private volatile boolean failed;
    private boolean used;
    /** Suppliers must be prompt local scalar reads, never Binder/I/O/callbacks or worker locks.
     * Production uses SystemClock.elapsedRealtime and the Service's existing volatile deadline. */
    I2pFetchWatchdogSlot(LongSupplier elapsedMs, LongSupplier generationDeadline) {
        this.elapsedMs = Objects.requireNonNull(elapsedMs);
        this.generationDeadline = Objects.requireNonNull(generationDeadline);
    }
    synchronized I2pCountedTlsChannel.FetchWindow begin() throws IOException {
        if (used || failed) { failed = true; throw new IOException("fetch-registration-already-used"); }
        used = true;
        try {
            long now = elapsedMs.getAsLong(), ceiling = generationDeadline.getAsLong();
            if (now < 0 || ceiling <= now) throw new IOException("fetch-registration-expired");
            long expires = Math.min(ceiling, Math.addExact(now, I2pReseedBootstrap.FETCH_MS));
            active = new Window(now, expires); // Publish before any external admission/provider work.
            return active;
        } catch (IOException refused) { failed = true; throw refused; }
        catch (RuntimeException unavailable) { failed = true; throw new IOException("fetch-clock-unavailable", unavailable); }
    }
    /** Independent watchdog path: no monitor, callback, filesystem, Binder or worker dependency. */
    boolean expired() {
        if (failed) return true;
        final var window = active;
        if (window == null || window.closed) return false;
        try {
            long now = elapsedMs.getAsLong(), ceiling = generationDeadline.getAsLong();
            if (now < 0 || ceiling <= now || now < window.started || now >= window.expires) { failed = true; return true; }
            return false;
        } catch (RuntimeException unavailable) { failed = true; return true; }
    }
    private final class Window implements I2pCountedTlsChannel.FetchWindow {
        final long started, expires;
        volatile boolean closed;
        Window(long started, long expires) { this.started = started; this.expires = expires; }
        @Override public void check() throws IOException { remainingMs(); }
        @Override public long remainingMs() throws IOException {
            if (failed || closed || active != this) throw new IOException("fetch-window-not-current");
            try {
                long now = elapsedMs.getAsLong(), ceiling = generationDeadline.getAsLong();
                if (now < 0 || ceiling <= now || now < started || now >= expires) {
                    failed = true; throw new IOException("fetch-window-expired");
                }
                return Math.min(expires, ceiling) - now;
            } catch (RuntimeException unavailable) { failed = true; throw new IOException("fetch-clock-unavailable", unavailable); }
        }
        @Override public void closeAfterChannelClosure() throws IOException {
            synchronized (I2pFetchWatchdogSlot.this) {
                remainingMs(); // Late cleanup can never erase an elapsed/observed expiry.
                closed = true; active = null;
            }
        }
    }
}
