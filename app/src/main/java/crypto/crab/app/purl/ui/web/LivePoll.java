package crypto.crab.app.purl.ui.web;

import java.io.IOException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/** One worker, one confirmed operation. Observations never change transport deadlines. */
final class LivePoll {
    static final int REGULAR_MS = 4000;
    static final int DRAIN_MS = 30000;
    static final int DRAIN_CALLS = (DRAIN_MS + REGULAR_MS - 1) / REGULAR_MS;
    private int remaining;
    private long startedAt = -1;
    private int fastIntervals;
    private long lastRender = -1;

    LivePoll(int limit) {
        remaining = limit - DRAIN_CALLS;
    }

    // Includes preparation, Start, decisions and all retirement observations before error cleanup.
    void charge() throws IOException {
        if (remaining <= 0) throw new IOException("Live control admission exhausted");
        remaining--;
    }

    void started(long now) {
        if (startedAt < 0) startedAt = now;
    }

    int interval(long now) {
        if (startedAt >= 0 && now >= startedAt && now - startedAt < 60000 && fastIntervals < 120) {
            fastIntervals++;
            return 500;
        }
        return REGULAR_MS;
    }

    boolean render(long now, boolean changed, boolean countdown) {
        if (!changed && lastRender >= 0 && (!countdown || now - lastRender < REGULAR_MS)) return false;
        lastRender = now;
        return true;
    }

    // The durable state is the pending decision / cancellation, never the notification.
    // Once the worker takes that action, even a late notification cannot buy another poll.
    synchronized void signal() {
        notifyAll();
    }

    synchronized boolean await(int millis, int action, AtomicInteger decision, BooleanSupplier cancelled) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(millis);
        while (action == 5 || decision.get() == 0 && !cancelled.getAsBoolean()) {
            long left = end - System.nanoTime();
            if (left <= 0) return false;
            TimeUnit.NANOSECONDS.timedWait(this, left);
        }
        return true;
    }
}
