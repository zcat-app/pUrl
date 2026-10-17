package crypto.crab.app.purl.i2p;

import java.util.Objects;
import java.util.function.LongSupplier;

/** Fixed B12 clocks for one explicitly started generation. This is not route readiness,
 * visit authority, an engine controller or retirement proof. The owner must observe before
 * starting work, run an independent watchdog, and act on terminal/discard results.
 * The monotonic clock must be a prompt local elapsed-millisecond read including suspend
 * (Android SystemClock.elapsedRealtime). No I/O or owner callbacks may run in that supplier.
 */
public final class I2pGenerationDeadlines {
    public enum Reason { ACTIVE, CANCELLED, STARTUP_LIMIT, SESSION_LIMIT, GENERATION_LIMIT, CLOCK_UNAVAILABLE }
    public enum Notice { NONE, STILL_CONNECTING, LOAD_REQUIRED, FIVE_MINUTES, ONE_MINUTE }
    private static final long STARTUP_MS = 10 * 60 * 1000L;
    private static final long SESSION_MS = 30 * 60 * 1000L;
    private static final long GENERATION_MS = 40 * 60 * 1000L;
    private final long confirmedStartMs;
    private final LongSupplier elapsedRealtimeMs;
    private long lastObservedMs;
    private long firstReadyElapsedMs = -1;
    private boolean discardPendingVisit;
    private Reason reason = Reason.ACTIVE;

    public I2pGenerationDeadlines(final long confirmedStartMs, final LongSupplier elapsedRealtimeMs) {
        if (confirmedStartMs < 0) throw new IllegalArgumentException("Nonnegative confirmed Start required");
        this.confirmedStartMs = confirmedStartMs;
        this.lastObservedMs = confirmedStartMs;
        this.elapsedRealtimeMs = Objects.requireNonNull(elapsedRealtimeMs);
    }

    /** Observe before admission as well as from the independent watchdog. ACTIVE only means
     * these clocks have not refused; all actual route/admission conditions remain external.
     */
    public synchronized Snapshot observe() {
        advance();
        return snapshot();
    }

    /** Owner reports the exact generation's first full viewer readiness, including native
     * lease and effective transport/tunnels. Repeated reports cannot renew any limit.
     * A report at/after the startup ceiling is refused even if the watchdog was delayed.
     */
    public synchronized Snapshot recordFullViewerReadiness() {
        advance();
        if (reason == Reason.ACTIVE && firstReadyElapsedMs < 0)
            firstReadyElapsedMs = lastObservedMs - confirmedStartMs;
        return snapshot();
    }

    /** Closes only this policy. Owner still owes admission revocation, physical retirement
     * and proxy barriers; CANCELLED must never be presented as verified I2P Off.
     */
    public synchronized Snapshot cancel() {
        advance();
        if (reason == Reason.ACTIVE) reason = Reason.CANCELLED;
        discardPendingVisit = true;
        return snapshot();
    }

    private void advance() {
        if (reason != Reason.ACTIVE) return;
        final long now;
        try { now = elapsedRealtimeMs.getAsLong(); }
        catch (RuntimeException unavailable) { finish(Reason.CLOCK_UNAVAILABLE); return; }
        if (now < lastObservedMs) { finish(Reason.CLOCK_UNAVAILABLE); return; }
        lastObservedMs = now;
        final long elapsed = now - confirmedStartMs;
        if (firstReadyElapsedMs < 0 && elapsed >= 120000) discardPendingVisit = true;
        // Report the earlier applicable limit even when observation missed several ceilings.
        // Accepted first readiness is before 10 minutes, so its 30-minute ceiling is
        // currently earlier than the independent 40-minute generation backstop.
        if (firstReadyElapsedMs < 0 && elapsed >= STARTUP_MS) finish(Reason.STARTUP_LIMIT);
        else if (firstReadyElapsedMs >= 0 && elapsed - firstReadyElapsedMs >= SESSION_MS)
            finish(Reason.SESSION_LIMIT);
        else if (elapsed >= GENERATION_MS) finish(Reason.GENERATION_LIMIT);
    }

    private void finish(final Reason terminal) {
        reason = terminal;
        discardPendingVisit = true;
    }

    private Snapshot snapshot() {
        final long elapsed = lastObservedMs - confirmedStartMs;
        final boolean readyOnce = firstReadyElapsedMs >= 0;
        final long remaining = reason != Reason.ACTIVE ? 0 : Math.min(GENERATION_MS - elapsed,
                readyOnce ? SESSION_MS - (elapsed - firstReadyElapsedMs) : STARTUP_MS - elapsed);
        final Notice notice;
        if (reason != Reason.ACTIVE) notice = Notice.NONE;
        else if (!readyOnce) notice = elapsed >= 120000 ? Notice.LOAD_REQUIRED
                : elapsed >= 60000 ? Notice.STILL_CONNECTING : Notice.NONE;
        else notice = remaining <= 60000 ? Notice.ONE_MINUTE
                : remaining <= 300000 ? Notice.FIVE_MINUTES : Notice.NONE;
        return new Snapshot(reason, notice, elapsed, remaining, readyOnce, discardPendingVisit);
    }

    /** Fixed-size facts for owner/UI consumption, never a lease or navigation receipt.
     * Notices describe current severity; callers deduplicate announcements, not this class.
     * discardPendingVisit stays true after delayed readiness. No method restores authority.
     */
    public static final class Snapshot {
        public final Reason reason;
        public final Notice notice;
        public final long elapsedSinceStartMs;
        public final long remainingMs;
        public final boolean hasReachedFullViewerReadiness;
        public final boolean discardPendingVisit;
        private Snapshot(final Reason reason, final Notice notice, final long elapsed, final long remaining,
                         final boolean readyOnce, final boolean discardPendingVisit) {
            this.reason = reason;
            this.notice = notice;
            this.elapsedSinceStartMs = elapsed;
            this.remainingMs = remaining;
            this.hasReachedFullViewerReadiness = readyOnce;
            this.discardPendingVisit = discardPendingVisit;
        }
    }
}
