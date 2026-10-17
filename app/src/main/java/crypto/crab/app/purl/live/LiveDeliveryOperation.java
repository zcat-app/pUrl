package crypto.crab.app.purl.live;

import android.os.SystemClock;

import java.io.IOException;
import java.util.concurrent.Executor;

/**
 * Process-owned lifecycle only. Production start is closed: there is no scanner
 * admission type/factory, native start/accept method, quota owner or content I/O.
 * Package-private observations consume future trusted adapter facts, not grants.
 */
public final class LiveDeliveryOperation {
    static final long SESSION_MS = 300_000, IO_MS = 60_000, OFFER_MS = 60_000;
    static final int CALLBACK_LIMIT = 64;
    public enum StartResult { UNAVAILABLE_REQUIRED_ADMISSION }
    public enum Phase { PREPARED, WAITING, OFFER, TRANSFER, RETIRING, RETIRED }
    public enum Outcome { NONE, TRANSPORT_ACKNOWLEDGED, TRANSPORT_BYTES_RECEIVED, FAILED }
    public enum Reason { NONE, CANCEL, EXIT, ROUTE_LOST, EXPIRED, IO_TIMEOUT, OFFER_TIMEOUT,
        DECLINED, TERMINAL, CLOCK_INVALID, CALLBACK_LIMIT }
    enum Decision { RECEIVE, DECLINE }
    interface Clock { long elapsedRealtime(); }
    /** Must be genuine native adapter facts covering core, sockets, workers and JNI callbacks. */
    interface NativeRetirement {
        void requestCancel() throws Exception;
        boolean coreActive() throws Exception;
        boolean retired() throws Exception;
    }
    /** Actual source/sink/provider worker retirement; never delete pending bytes or release quota here. */
    interface StorageRetirement {
        void requestRetirement() throws Exception;
        boolean retired() throws Exception;
    }
    private static final Object LOCK = new Object();
    private static LiveDeliveryOperation active;
    private static long sequence;

    /** Nonserializable process-local identity; a primitive ID cannot reconstruct it after process loss. */
    public static final class Handle {
        private final LiveDeliveryOperation owner;
        private Handle(LiveDeliveryOperation owner) { this.owner = owner; }
    }
    public static final class Snapshot {
        public final long identifier, absoluteDeadline, ioDeadline, offerDeadline;
        public final Phase phase;
        public final Outcome outcome;
        public final Reason reason;
        public final int callbacks, dispatches;
        public final boolean retirementPending;
        private Snapshot(LiveDeliveryOperation owner) {
            identifier = owner.id; absoluteDeadline = owner.absoluteDeadline;
            ioDeadline = owner.ioDeadline; offerDeadline = owner.offerDeadline;
            phase = owner.phase; outcome = owner.outcome; reason = owner.reason;
            callbacks = owner.callbacks; dispatches = owner.dispatches;
            retirementPending = owner.phase == Phase.RETIRING;
        }
    }
    /** Detach is observer retirement, not transfer cancellation or a replacement operation. */
    public static final class Attachment implements AutoCloseable {
        private final LiveDeliveryOperation owner;
        private boolean detached;
        private Attachment(LiveDeliveryOperation owner) { this.owner = owner; }
        public Snapshot snapshot() { synchronized (LOCK) { return detached ? null : new Snapshot(owner); } }
        @Override public void close() { synchronized (LOCK) { detached = true; } }
    }
    static final class CallbackScope implements AutoCloseable {
        private final LiveDeliveryOperation owner;
        private boolean closed;
        private CallbackScope(LiveDeliveryOperation owner) { this.owner = owner; }
        @Override public void close() {
            synchronized (LOCK) {
                if (closed) return;
                closed = true; owner.callbacks--; owner.reconcileLocked();
            }
        }
    }

    private final long id;
    private final LiveDeliveryPlan plan;
    private final Clock clock;
    private final Executor worker;
    private final NativeRetirement nativeOwner;
    private final StorageRetirement storageOwner;
    private final Handle handle;
    private Phase phase = Phase.PREPARED;
    private Outcome outcome = Outcome.NONE;
    private Reason reason = Reason.NONE;
    private long absoluteDeadline = -1, ioDeadline = -1, offerDeadline = -1, lastNow;
    private int callbacks, dispatches;
    private boolean fenced, pumpPending, nativeCancelIssued, storageCancelIssued;
    private boolean nativeRetired, nativeCoreActive, storageRetired;

    private LiveDeliveryOperation(long id, LiveDeliveryPlan plan, Clock clock, Executor worker,
            NativeRetirement nativeOwner, StorageRetirement storageOwner) {
        this.id = id; this.plan = plan; this.clock = clock; this.worker = worker;
        this.nativeOwner = nativeOwner; this.storageOwner = storageOwner;
        handle = new Handle(this);
        nativeRetired = nativeOwner == null; nativeCoreActive = nativeOwner != null; storageRetired = storageOwner == null;
        lastNow = nowLocked();
    }
    public static LiveDeliveryOperation prepare(LiveDeliveryPlan plan) throws IOException {
        return prepare(plan, SystemClock::elapsedRealtime, null, null, null);
    }
    /** Fact-only seam for trusted adapter integration/model tests; it cannot start or admit delivery. */
    static LiveDeliveryOperation prepare(LiveDeliveryPlan plan, Clock clock, Executor worker,
            NativeRetirement nativeOwner, StorageRetirement storageOwner) throws IOException {
        if (plan == null || clock == null || !plan.routeCurrent()) throw new IOException("Delivery plan unavailable");
        if ((nativeOwner != null || storageOwner != null) && worker == null) throw new IOException("Retirement worker required");
        synchronized (LOCK) {
            if (active != null) throw new IOException("Live operation still owned");
            if (!plan.routeCurrent()) throw new IOException("Captured route became unavailable");
            if (sequence == Long.MAX_VALUE) throw new IOException("Live identity exhausted");
            active = new LiveDeliveryOperation(++sequence, plan, clock, worker, nativeOwner, storageOwner);
            return active;
        }
    }
    public static LiveDeliveryOperation retained(Handle handle) {
        synchronized (LOCK) { return handle != null && active == handle.owner ? active : null; }
    }
    public StartResult start() { return StartResult.UNAVAILABLE_REQUIRED_ADMISSION; }
    public LiveDeliveryPlan plan() { return plan; }
    public Handle handle() { return handle; }
    public Attachment attach() { return new Attachment(this); }
    public Snapshot snapshot() { synchronized (LOCK) { return new Snapshot(this); } }
    public boolean retired() { synchronized (LOCK) { return phase == Phase.RETIRED; } }
    public boolean busy() { synchronized (LOCK) { return active == this; } }

    private long nowLocked() {
        final long now = clock.elapsedRealtime();
        if (now < 0 || now < lastNow) throw new IllegalStateException("Invalid monotonic delivery clock");
        lastNow = now; return now;
    }
    private static long deadline(long now, long duration) {
        if (now > Long.MAX_VALUE - duration) throw new IllegalStateException("Delivery clock exhausted");
        return now + duration;
    }
    private void fenceLocked(Reason value) {
        if (fenced) return;
        fenced = true; reason = value; phase = Phase.RETIRING;
    }
    private boolean currentLocked(long expected) {
        if (active != this || expected != id || fenced) return false;
        final long now;
        try { now = nowLocked(); }
        catch (IllegalStateException invalid) { fenceLocked(Reason.CLOCK_INVALID); return false; }
        if (now > Long.MAX_VALUE - SESSION_MS) { fenceLocked(Reason.CLOCK_INVALID); return false; }
        if (!plan.routeCurrent()) fenceLocked(Reason.ROUTE_LOST);
        else if (absoluteDeadline >= 0 && now >= absoluteDeadline) fenceLocked(Reason.EXPIRED);
        else if (offerDeadline >= 0 && now >= offerDeadline) fenceLocked(Reason.OFFER_TIMEOUT);
        else if (ioDeadline >= 0 && now >= ioDeadline) fenceLocked(Reason.IO_TIMEOUT);
        return !fenced;
    }
    /** Sender setup observes I/O ownership; it does not allocate code or arm absolute expiry. */
    boolean observeSenderSetup(long expected) {
        final boolean accepted;
        synchronized (LOCK) {
            accepted = nativeOwner != null && currentLocked(expected)
                    && plan.direction() == LiveDeliveryPlan.Direction.SEND && phase == Phase.PREPARED;
            if (accepted) { phase = Phase.WAITING; ioDeadline = deadline(lastNow, IO_MS); }
        }
        pumpIfFenced(); return accepted;
    }
    boolean observeCodeAllocated(long expected) {
        final boolean accepted;
        synchronized (LOCK) {
            accepted = nativeOwner != null && currentLocked(expected) && plan.direction() == LiveDeliveryPlan.Direction.SEND
                    && phase == Phase.WAITING && absoluteDeadline < 0;
            if (accepted) absoluteDeadline = deadline(lastNow, SESSION_MS);
        }
        pumpIfFenced(); return accepted;
    }
    boolean observeReceiverConnect(long expected) {
        final boolean accepted;
        synchronized (LOCK) {
            accepted = nativeOwner != null && currentLocked(expected)
                    && plan.direction() == LiveDeliveryPlan.Direction.RECEIVE && phase == Phase.PREPARED;
            if (accepted) { final long now = lastNow; phase = Phase.WAITING;
                absoluteDeadline = deadline(now, SESSION_MS); ioDeadline = deadline(now, IO_MS); }
        }
        pumpIfFenced(); return accepted;
    }
    boolean observeProgress(long expected, long returnedBytes) {
        final boolean accepted;
        synchronized (LOCK) {
            accepted = nativeOwner != null && currentLocked(expected)
                    && ioDeadline >= 0 && returnedBytes > 0;
            if (accepted) ioDeadline = deadline(lastNow, IO_MS);
        }
        pumpIfFenced(); return accepted;
    }
    boolean observeOffer(long expected) {
        final boolean accepted;
        synchronized (LOCK) {
            accepted = nativeOwner != null && currentLocked(expected)
                    && plan.direction() == LiveDeliveryPlan.Direction.RECEIVE && phase == Phase.WAITING;
            if (accepted) { phase = Phase.OFFER; offerDeadline = Math.min(absoluteDeadline, deadline(lastNow, OFFER_MS)); }
        }
        pumpIfFenced(); return accepted;
    }
    /** Records the trusted decision after the existing storage owner reserves; grants no native Accept. */
    boolean observeDecision(long expected, Decision decision) {
        final boolean accepted;
        synchronized (LOCK) {
            accepted = nativeOwner != null && decision != null && currentLocked(expected) && phase == Phase.OFFER;
            if (accepted && decision == Decision.RECEIVE && storageOwner == null) return false;
            if (accepted && decision == Decision.DECLINE) fenceLocked(Reason.DECLINED);
            else if (accepted) { phase = Phase.TRANSFER; offerDeadline = -1; } // A UI decision is not I/O progress.
        }
        pumpIfFenced(); return accepted;
    }
    CallbackScope enterCallback(long expected) {
        CallbackScope scope = null;
        synchronized (LOCK) {
            if (nativeOwner != null && currentLocked(expected)) {
                if (callbacks >= CALLBACK_LIMIT) fenceLocked(Reason.CALLBACK_LIMIT);
                else { callbacks++; scope = new CallbackScope(this); }
            }
        }
        pumpIfFenced(); return scope;
    }
    boolean observeSenderPayloadStarted(long expected) {
        final boolean accepted;
        synchronized (LOCK) {
            accepted = nativeOwner != null && currentLocked(expected) && plan.direction() == LiveDeliveryPlan.Direction.SEND
                    && phase == Phase.WAITING && absoluteDeadline >= 0;
            if (accepted) phase = Phase.TRANSFER;
        }
        pumpIfFenced(); return accepted;
    }
    boolean observeOutcome(long expected, Outcome value) {
        final boolean accepted;
        synchronized (LOCK) {
            accepted = nativeOwner != null && value != null && value != Outcome.NONE && currentLocked(expected)
                    && (value == Outcome.FAILED && phase != Phase.PREPARED
                    || value == Outcome.TRANSPORT_ACKNOWLEDGED && plan.direction() == LiveDeliveryPlan.Direction.SEND
                        && phase == Phase.TRANSFER && absoluteDeadline >= 0
                    || value == Outcome.TRANSPORT_BYTES_RECEIVED && plan.direction() == LiveDeliveryPlan.Direction.RECEIVE
                        && phase == Phase.TRANSFER);
            if (accepted) { outcome = value; fenceLocked(Reason.TERMINAL); }
        }
        pumpIfFenced(); return accepted;
    }
    public void tick() {
        synchronized (LOCK) { currentLocked(id); }
        pumpIfFenced();
    }
    public void cancel(Reason value) {
        if (value != Reason.CANCEL && value != Reason.EXIT && value != Reason.ROUTE_LOST)
            throw new IllegalArgumentException("Invalid explicit cancellation");
        synchronized (LOCK) { if (active == this) fenceLocked(value); }
        pumpIfFenced();
    }
    /** Finite observation only; no timer, sleep or timeout can manufacture a retirement receipt. */
    public void refreshRetirement() { pumpIfFenced(); }
    private void pumpIfFenced() {
        synchronized (LOCK) {
            if (active != this || !fenced || pumpPending) return;
            // Genuine terminal facts are final for this fenced owner; wait only for its entered bodies/dispatches.
            if (!nativeCoreActive && nativeRetired && storageRetired) { reconcileLocked(); return; }
            pumpPending = true; dispatches++; // Own the dispatch before submission, including ambiguous rejection.
        }
        final var once = new java.util.concurrent.atomic.AtomicBoolean();
        try { worker.execute(() -> { if (once.compareAndSet(false, true)) retirementPump(); }); }
        catch (RuntimeException rejectedOrAmbiguous) {
            // Do not assume execute() throwing proved the Runnable absent. Its reserved ownership remains.
        }
    }
    private void retirementPump() {
        boolean complete = false, core = true, nativeDone = false, storageDone = false;
        try {
            if (nativeOwner != null && !nativeCancelIssued) { nativeCancelIssued = true; nativeOwner.requestCancel(); }
            if (storageOwner != null && !storageCancelIssued) { storageCancelIssued = true; storageOwner.requestRetirement(); }
            core = nativeOwner != null && nativeOwner.coreActive();
            nativeDone = nativeOwner == null || nativeOwner.retired();
            storageDone = storageOwner == null || storageOwner.retired();
            complete = true;
        } catch (Exception | LinkageError unavailable) { /* No raw backend message or inferred retirement. */ }
        finally {
            synchronized (LOCK) {
                if (complete) { nativeCoreActive = core; nativeRetired = nativeDone; storageRetired = storageDone; }
                pumpPending = false; dispatches--; reconcileLocked();
            }
        }
    }
    private void reconcileLocked() {
        if (active != this || !fenced || callbacks != 0 || dispatches != 0
                || nativeCoreActive || !nativeRetired || !storageRetired) return;
        phase = Phase.RETIRED; active = null;
    }
}
