package crypto.crab.app.purl.ui.web;

import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Two-phase monotonic deadline for direct large archive extraction only:
 * 30s for native capture through exact sealed/verified receipt, then 60s for local
 * selection preparation anchored to that exact receipt timestamp.
 * Fails closed off-main via a daemon watchdog even if the main thread is blocked,
 * and re-checks monotonic time at every phase transition and publication point.
 */
final class DirectExtractionDeadline {
    static final long CAPTURE_TIMEOUT_MS = 30_000L;
    static final long PREPARE_TIMEOUT_MS = 60_000L;

    enum Phase { CAPTURE, PREPARATION, COMPLETED, CANCELLED, EXPIRED }

    @FunctionalInterface
    interface Clock {
        long nowNanos();
    }

    @FunctionalInterface
    interface Scheduler {
        ScheduledFuture<?> schedule(Runnable task, long delayNanos);
    }

    private static final ScheduledThreadPoolExecutor SHARED_EXECUTOR = createExecutor();

    private static ScheduledThreadPoolExecutor createExecutor() {
        final var executor = new ScheduledThreadPoolExecutor(1, runnable -> {
            final var thread = new Thread(runnable, "purl-archive-deadline");
            thread.setDaemon(true);
            return thread;
        });
        executor.setKeepAliveTime(15, TimeUnit.SECONDS);
        executor.allowCoreThreadTimeOut(true);
        executor.setRemoveOnCancelPolicy(true);
        return executor;
    }

    private static final Scheduler DEFAULT_SCHEDULER =
            (task, delayNanos) -> SHARED_EXECUTOR.schedule(task, Math.max(0L, delayNanos), TimeUnit.NANOSECONDS);

    private final Clock clock;
    private final Scheduler scheduler;
    private final long captureTimeoutNanos;
    private final long preparationTimeoutNanos;
    private final long captureStartNanos;
    private final long captureDeadlineNanos;

    private Phase phase = Phase.CAPTURE;
    private Phase expiredPhase;
    private boolean preparationStarted;
    private long preparationStartNanos;
    private long preparationDeadlineNanos;
    private boolean completed;
    private long completedNanos;
    private Runnable onExpire;
    private boolean armed;
    private boolean expiryNotified;
    private ScheduledFuture<?> scheduled;

    DirectExtractionDeadline(Clock clock) {
        this(clock, DEFAULT_SCHEDULER, CAPTURE_TIMEOUT_MS, PREPARE_TIMEOUT_MS);
    }

    DirectExtractionDeadline(Clock clock, long captureTimeoutMs, long preparationTimeoutMs) {
        this(clock, DEFAULT_SCHEDULER, captureTimeoutMs, preparationTimeoutMs);
    }

    DirectExtractionDeadline(Clock clock, Scheduler scheduler, long captureTimeoutMs, long preparationTimeoutMs) {
        if (clock == null || scheduler == null) throw new IllegalArgumentException("Missing deadline clock or scheduler");
        if (captureTimeoutMs <= 0L || preparationTimeoutMs <= 0L)
            throw new IllegalArgumentException("Deadline timeout must be positive");
        this.clock = clock;
        this.scheduler = scheduler;
        this.captureTimeoutNanos = TimeUnit.MILLISECONDS.toNanos(captureTimeoutMs);
        this.preparationTimeoutNanos = TimeUnit.MILLISECONDS.toNanos(preparationTimeoutMs);
        this.captureStartNanos = clock.nowNanos();
        this.captureDeadlineNanos = captureStartNanos + captureTimeoutNanos;
    }

    void arm(Runnable onExpire) {
        Runnable notify = null;
        synchronized (this) {
            if (armed) throw new IllegalStateException("Direct extraction deadline already armed");
            armed = true;
            this.onExpire = onExpire;
            if (phase == Phase.CANCELLED || phase == Phase.COMPLETED) return;
            if (phase == Phase.EXPIRED) {
                notify = takeExpiryCallbackLocked();
            } else {
                final long now = clock.nowNanos();
                final long remaining = activeDeadlineNanosLocked() - now;
                if (remaining <= 0L) notify = expireLocked(phase);
                else rescheduleLocked(remaining);
            }
        }
        if (notify != null) notify.run();
    }

    /** True if cancelled or past the active monotonic phase deadline. */
    boolean isStopped() {
        Runnable notify = null;
        final boolean stopped;
        synchronized (this) {
            if (phase == Phase.CANCELLED || phase == Phase.EXPIRED) return true;
            if (phase == Phase.COMPLETED) return false;
            final long now = clock.nowNanos();
            if (now - activeDeadlineNanosLocked() >= 0L) {
                notify = expireLocked(phase);
                stopped = true;
            } else {
                stopped = false;
            }
        }
        if (notify != null) notify.run();
        return stopped;
    }

    /**
     * Transition from CAPTURE to PREPARATION only after exact receipt seal and verification,
     * anchoring the 60s preparation budget strictly to this monotonic timestamp.
     */
    boolean markReceiptSealedAndVerified() {
        Runnable notify = null;
        synchronized (this) {
            if (phase != Phase.CAPTURE) return false;
            final long now = clock.nowNanos();
            if (now - captureDeadlineNanos >= 0L) {
                notify = expireLocked(Phase.CAPTURE);
            } else {
                phase = Phase.PREPARATION;
                preparationStarted = true;
                preparationStartNanos = now;
                preparationDeadlineNanos = now + preparationTimeoutNanos;
                if (armed) rescheduleLocked(preparationTimeoutNanos);
                return true;
            }
        }
        if (notify != null) notify.run();
        return false;
    }

    /** Final monotonic publication gate on main immediately before opening PrivateLibraryActivity. */
    boolean admitHandoff() {
        Runnable notify = null;
        synchronized (this) {
            if (phase != Phase.PREPARATION) return false;
            final long now = clock.nowNanos();
            if (now - preparationDeadlineNanos >= 0L) {
                notify = expireLocked(Phase.PREPARATION);
            } else {
                phase = Phase.COMPLETED;
                completed = true;
                completedNanos = now;
                cancelScheduledLocked();
                return true;
            }
        }
        if (notify != null) notify.run();
        return false;
    }

    void cancel() {
        synchronized (this) {
            if (phase == Phase.CAPTURE || phase == Phase.PREPARATION) {
                phase = Phase.CANCELLED;
                cancelScheduledLocked();
            }
        }
    }

    synchronized Phase phase() { return phase; }
    synchronized Phase expiredPhase() { return expiredPhase; }
    synchronized boolean isExpired() { return phase == Phase.EXPIRED; }

    synchronized long captureElapsedMs() {
        final long end = preparationStarted ? preparationStartNanos : clock.nowNanos();
        return TimeUnit.NANOSECONDS.toMillis(Math.max(0L, end - captureStartNanos));
    }

    synchronized long preparationElapsedMs() {
        if (!preparationStarted) return -1L;
        final long end = completed ? completedNanos : clock.nowNanos();
        return TimeUnit.NANOSECONDS.toMillis(Math.max(0L, end - preparationStartNanos));
    }

    private long activeDeadlineNanosLocked() {
        return phase == Phase.CAPTURE ? captureDeadlineNanos : preparationDeadlineNanos;
    }

    private void rescheduleLocked(long delayNanos) {
        cancelScheduledLocked();
        final Phase expectedPhase = phase;
        scheduled = scheduler.schedule(() -> onWatchdog(expectedPhase), Math.max(0L, delayNanos));
    }

    private void cancelScheduledLocked() {
        final var active = scheduled;
        scheduled = null;
        if (active != null) active.cancel(false);
    }

    private Runnable expireLocked(Phase failedPhase) {
        phase = Phase.EXPIRED;
        expiredPhase = failedPhase;
        cancelScheduledLocked();
        return takeExpiryCallbackLocked();
    }

    private Runnable takeExpiryCallbackLocked() {
        if (!armed || expiryNotified || onExpire == null) return null;
        expiryNotified = true;
        return onExpire;
    }

    private void onWatchdog(Phase expectedPhase) {
        Runnable notify = null;
        synchronized (this) {
            if (phase != expectedPhase || (phase != Phase.CAPTURE && phase != Phase.PREPARATION)) return;
            final long remaining = activeDeadlineNanosLocked() - clock.nowNanos();
            if (remaining > 0L) {
                rescheduleLocked(remaining);
                return;
            }
            notify = expireLocked(phase);
        }
        if (notify != null) notify.run();
    }
}
