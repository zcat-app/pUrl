package crypto.crab.app.purl.i2p;

import crypto.crab.app.purl.ui.web.I2pRoutePolicy;

import java.util.IdentityHashMap;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongSupplier;

/** One confirmed parent attempt. Local event bookkeeping, never proof of Android/IPC/route facts.
 * The controller must validate external facts before reporting them and recheck admission at each
 * effect boundary. There is no router, renderer registry, persistence or byte-budget implementation.
 * Methods perform only local operations; the supplied elapsedRealtime read must be prompt/local.
 */
final class I2pGenerationOwner {
    enum Cause { CANCEL, STOP, BACKGROUND, LOCKED, NETWORK_CHANGED, OWNER_LOST, MAPPING_CHANGED,
        ENGINE_LOST, NATIVE_LOST, START_FAILED, STATE_REFUSAL, RESOURCE_REFUSAL, PROCESS_LOST, PROTOCOL_FAILURE, DEADLINE }
    enum Retirement { ACTIVE, STOPPING, BLOCKED, COMPLETE }
    enum Barrier { PROCESS, WRITERS, NATIVE }
    enum Acceptance { ACCEPTED, DUPLICATE, FOREIGN, CONFLICT }

    /** Process-local identity only. Wire authentication must map to this exact instance. */
    static final class Epoch { private Epoch() { } }
    static final class Cohort {
        private final I2pGenerationOwner owner;
        private Cohort(I2pGenerationOwner owner) { this.owner = owner; }
    }
    static final class Worker {
        final int pid, uid;
        final long startTicks;
        private final I2pGenerationOwner owner;
        private final Object binder;
        private Worker(I2pGenerationOwner owner, int pid, int uid, long startTicks, Object binder) {
            this.owner = owner; this.pid = pid; this.uid = uid;
            this.startTicks = startTicks; this.binder = binder;
        }
    }
    static final class WorkerResult {
        final Acceptance acceptance;
        final Worker worker;
        private WorkerResult(Acceptance acceptance, Worker worker) {
            this.acceptance = acceptance; this.worker = worker;
        }
    }
    static final class Session {
        private Object renderer;
        private boolean attached = true;
        private Reattach reattach;
        private Ready ready;
        private Visit visit;
        private Session(Object renderer) { this.renderer = renderer; }
    }
    static final class Reattach {
        private final Session session;
        private final long detachedElapsedMs;
        private Reattach(Session session, long detachedElapsedMs) {
            this.session = session; this.detachedElapsedMs = detachedElapsedMs;
        }
    }
    static final class Ready {
        private final Session session;
        private final Object renderer, lease;
        private Ready(Session session, Object lease) {
            this.session = session; this.renderer = session.renderer; this.lease = lease;
        }
    }
    static final class Visit {
        private final Session session;
        private final Object renderer;
        private final String exactUrl;
        private final boolean initial;
        private Visit(Session session, String exactUrl, boolean initial) {
            this.session = session; this.renderer = session.renderer;
            this.exactUrl = exactUrl; this.initial = initial;
        }
    }
    /** Retain/transfer this original observation; receiving it later must not reset a worker clock.
     * A future worker must authenticate epoch/same boot/range and refuse after its own expiry.
     */
    static final class FirstReady {
        final Epoch epoch;
        final long confirmedStartMs, elapsedAtReadinessMs;
        private FirstReady(Epoch epoch, long confirmedStartMs, long elapsedAtReadinessMs) {
            this.epoch = epoch; this.confirmedStartMs = confirmedStartMs;
            this.elapsedAtReadinessMs = elapsedAtReadinessMs;
        }
    }
    static final class WireObservation {
        final long at, received, sent, total;
        final int peers, reseeds, peerLimit;
        WireObservation(long at, long received, long sent, long total, int peers, int reseeds, int peerLimit) {
            if (at < 0 || received < 0 || sent < 0 || total < 0 || peers < 0 || reseeds < 0 || reseeds > 1
                    || peerLimit < 0 || peers > peerLimit || received > Long.MAX_VALUE - sent
                    || total != received + sent) throw new IllegalArgumentException("Invalid observed counters");
            this.at = at; this.received = received; this.sent = sent; this.total = total;
            this.peers = peers; this.reseeds = reseeds; this.peerLimit = peerLimit;
        }
    }
    static final class Snapshot {
        final Cause cause;
        final I2pWireTerminalRecord.Reason wireTerminal;
        final WireObservation wire;
        final Retirement retirement;
        final I2pGenerationDeadlines.Snapshot deadlines;
        final FirstReady firstReady;
        private Snapshot(Cause cause, Retirement retirement,
                         I2pGenerationDeadlines.Snapshot deadlines, FirstReady firstReady,
                         I2pWireTerminalRecord.Reason wireTerminal, WireObservation wire) {
            this.cause = cause; this.retirement = retirement;
            this.deadlines = deadlines; this.firstReady = firstReady;
            this.wireTerminal = cause == Cause.PROCESS_LOST ? wireTerminal : null;
            this.wire = wire;
        }
    }

    private final Epoch epoch = new Epoch();
    private final I2pRoutePolicy policy;
    private final Object network;
    private final long confirmedStartMs;
    private final I2pGenerationDeadlines deadlines;
    private final AtomicReference<Cause> cause = new AtomicReference<>();
    private final IdentityHashMap<Session, Boolean> sessions = new IdentityHashMap<>();
    private final Session initialSession;
    private Cohort cohort;
    private Worker worker;
    private FirstReady firstReady;
    private I2pWireTerminalRecord.Reason wireTerminal;
    private WireObservation wire;
    private boolean dispatched, runClaimed, engineReady, binderDead, processAbsent, serviceRetired, writersRetired,
            nativeCleared, conflictingWorker;
    private final java.util.EnumSet<Barrier> failed = java.util.EnumSet.noneOf(Barrier.class);

    I2pGenerationOwner(long confirmedStartMs, LongSupplier elapsedRealtimeMs,
                       I2pRoutePolicy policy, Object capturedNetwork, Object initialRenderer) {
        this.policy = Objects.requireNonNull(policy);
        this.network = Objects.requireNonNull(capturedNetwork);
        this.confirmedStartMs = confirmedStartMs;
        this.deadlines = new I2pGenerationDeadlines(confirmedStartMs, elapsedRealtimeMs);
        initialSession = new Session(Objects.requireNonNull(initialRenderer));
        sessions.put(initialSession, Boolean.TRUE);
    }

    Epoch epoch() { return epoch; }
    Session initialSession() { return initialSession; }
    I2pRoutePolicy policy() { return policy; }

    /** Closes the latch without waiting for UI/owner locks. Does not retire any physical resource. */
    void revoke(Cause reason) { cause.compareAndSet(null, Objects.requireNonNull(reason)); }
    void networkChanged(Object observedNetwork) { if (observedNetwork != network) revoke(Cause.NETWORK_CHANGED); }
    void mappingChanged(I2pRoutePolicy observedPolicy) { if (observedPolicy != policy) revoke(Cause.MAPPING_CHANGED); }

    synchronized Cohort reserveNative(Epoch expected) {
        refresh();
        if (expected != epoch || !owned() || cohort != null) return null;
        cohort = new Cohort(this);
        return cohort;
    }

    /** Call BEFORE a service-start effect is possible. An uncertain dispatch never becomes absent. */
    synchronized boolean beginServiceStart(Epoch expected, Cohort reservation) {
        refresh();
        if (expected != epoch || !owned() || !matches(reservation) || dispatched) return false;
        dispatched = true;
        return true;
    }

    /** Caller already authenticated the receipt. Late first identity remains owned after Cancel.
     * On CONFLICT the caller still owns any unexpected external handle; replacement stays blocked.
     */
    synchronized WorkerResult acceptWorker(Epoch expected, int pid, int uid, long startTicks, Object binder) {
        refresh();
        if (expected != epoch || !dispatched) return new WorkerResult(Acceptance.FOREIGN, null);
        if (pid <= 0 || uid < 0 || startTicks <= 0 || binder == null)
            throw new IllegalArgumentException("Validated worker identity required");
        if (worker == null) {
            if (serviceRetired) {
                conflictingWorker = true;
                revoke(Cause.PROTOCOL_FAILURE);
                return new WorkerResult(Acceptance.CONFLICT, null);
            }
            worker = new Worker(this, pid, uid, startTicks, binder);
            return new WorkerResult(Acceptance.ACCEPTED, worker);
        }
        if (worker.pid == pid && worker.uid == uid && worker.startTicks == startTicks && worker.binder == binder)
            return new WorkerResult(Acceptance.DUPLICATE, worker);
        conflictingWorker = true;
        revoke(Cause.PROTOCOL_FAILURE);
        return new WorkerResult(Acceptance.CONFLICT, worker);
    }

    /** One RUN authority only. Real state/resource admission must precede this call. PREPARE opens
     * no persistent router files; RUN starts writer responsibility even if startup subsequently fails.
     */
    synchronized boolean claimRun(Worker expected) {
        refresh();
        if (!owned() || !matches(expected) || runClaimed) return false;
        runClaimed = true;
        return true;
    }

    synchronized boolean engineReady(Worker expected, I2pRoutePolicy naming, Object observedNetwork) {
        refresh();
        if (!owned() || !matches(expected) || !runClaimed || naming != policy || observedNetwork != network)
            return false;
        engineReady = true;
        return true;
    }

    /** The actual coordinator must have validated this exact current lease before reporting it. */
    synchronized Ready reportFullReady(Session session, Worker expected, Cohort reservation,
                                        Object renderer, Object nativeLease) {
        refresh();
        if (!owned() || !engineReady || !matches(expected) || !matches(reservation)
                || !attached(session) || session.renderer != renderer || nativeLease == null) return null;
        if (session.ready != null) return session.ready.lease == nativeLease ? session.ready : null;
        final var observed = deadlines.recordFullViewerReadiness();
        if (observed.reason != I2pGenerationDeadlines.Reason.ACTIVE) {
            revoke(Cause.DEADLINE); refresh(); return null;
        }
        // A delayed clock read can discard initial authority even when this is the first ready event.
        discardInitial(observed);
        if (cause.get() != null) { refresh(); return null; }
        if (firstReady == null) firstReady = new FirstReady(epoch, confirmedStartMs, observed.elapsedSinceStartMs);
        session.ready = new Ready(session, nativeLease);
        return session.ready;
    }

    /** Explicit initial confirmation only. Caller owns exact URL validation/consent, never bookmarks. */
    synchronized Visit prepareInitialVisit(Session session, String exactUrl) {
        final var observed = refresh();
        if (!owned() || !attached(session) || firstReady != null || observed.discardPendingVisit) return null;
        return putVisit(session, exactUrl, true);
    }

    /** Explicit Load after current readiness; sticky initial-Visit discard does not forbid new consent. */
    synchronized Visit prepareLoad(Ready ready, String exactUrl) {
        refresh();
        if (!ready(ready)) return null;
        return putVisit(ready.session, exactUrl, false);
    }

    private Visit putVisit(Session session, String exactUrl, boolean initial) {
        if (exactUrl == null || exactUrl.isEmpty()) throw new IllegalArgumentException("Exact accepted URL required");
        session.visit = new Visit(session, exactUrl, initial);
        return session.visit;
    }

    /** One-use local handoff. Recheck the Ready capability at the eventual request effect boundary. */
    synchronized String consume(Visit visit, Ready ready) {
        refresh();
        if (visit == null || !ready(ready) || visit.session != ready.session
                || visit.renderer != ready.renderer || visit.session.visit != visit) return null;
        visit.session.visit = null;
        return visit.exactUrl;
    }

    synchronized boolean isCurrent(Ready ready) { refresh(); return ready(ready); }

    synchronized void cancelVisit(Visit visit) {
        if (visit != null && sessions.containsKey(visit.session) && visit.session.visit == visit)
            visit.session.visit = null;
    }

    /** Local membership only, not Android visibility, a lease or process-retirement evidence. */
    synchronized boolean retains(Session session) { refresh(); return sessions.containsKey(session); }
    synchronized boolean isAttached(Session session, Object renderer) {
        refresh(); return cause.get() == null && attached(session) && session.renderer == renderer;
    }

    synchronized Session join(Object renderer) {
        refresh();
        if (!owned()) return null; // A new viewer cannot replace a missing configuration owner.
        final var session = new Session(Objects.requireNonNull(renderer));
        sessions.put(session, Boolean.TRUE);
        return session;
    }

    synchronized Reattach detachForRecreation(Session session) {
        final var observed = refresh();
        if (cause.get() != null || !attached(session)) return null;
        session.attached = false;
        session.renderer = null;
        session.visit = null;
        session.ready = null;
        session.reattach = new Reattach(session, observed.elapsedSinceStartMs);
        return session.reattach;
    }

    synchronized Session reattach(Reattach receipt, Object renderer) {
        refresh();
        if (cause.get() != null || receipt == null || !sessions.containsKey(receipt.session)
                || receipt.session.reattach != receipt || receipt.session.attached) return null;
        final var session = receipt.session;
        session.renderer = Objects.requireNonNull(renderer);
        session.attached = true;
        session.reattach = null;
        return session;
    }

    synchronized void closeSession(Session session) {
        refresh();
        if (session != null && sessions.remove(session) != null) {
            session.visit = null; session.ready = null; session.reattach = null;
            session.renderer = null; session.attached = false;
            if (sessions.isEmpty()) revoke(Cause.OWNER_LOST);
        }
    }

    synchronized boolean binderDied(Worker expected) {
        refresh();
        if (!matches(expected)) return false;
        binderDead = true; revoke(Cause.PROCESS_LOST); processEvidence(); return true;
    }

    synchronized boolean processAbsent(Worker expected) {
        refresh();
        if (!matches(expected)) return false;
        processAbsent = true; revoke(Cause.PROCESS_LOST); processEvidence(); return true;
    }

    /** Original authenticated STAGE only; never readiness, work or retirement authority. */
    synchronized boolean observeWire(Worker expected, WireObservation observation) {
        if (!matches(expected) || !runClaimed || observation == null || cause.get() != null
                || (wire != null && (observation.at < wire.at || observation.received < wire.received
                    || observation.sent < wire.sent || observation.total < wire.total
                    || wire.peerLimit > 0 && observation.peerLimit != wire.peerLimit))) return false;
        wire = observation; return true;
    }
    /** Original Binder AND kernel retirement required even to interpret advisory bytes. */
    synchronized boolean observeWireTerminal(Worker expected, I2pWireTerminalRecord.Reason reason) {
        if (!matches(expected) || !runClaimed || !binderDead || !processAbsent || reason == null
                || wireTerminal != null) return false;
        wireTerminal = reason; return true;
    }

    private void processEvidence() { if (binderDead && processAbsent) failed.remove(Barrier.PROCESS); }

    /** Requires the separate verified writer/descriptor proof, not merely the two process events. */
    synchronized boolean writersRetired(Worker expected) {
        refresh();
        if (!matches(expected) || !runClaimed || !binderDead || !processAbsent) return false;
        writersRetired = true; failed.remove(Barrier.WRITERS); return true;
    }

    /** Means the existing coordinator drained all renderers, pending application and proxy clear. */
    synchronized boolean nativeCleared(Cohort expected) {
        refresh();
        if (!matches(expected)) return false;
        revoke(Cause.NATIVE_LOST);
        nativeCleared = true; failed.remove(Barrier.NATIVE); return true;
    }

    /** Reports failed process observation for this possibly dispatched attempt before identity arrives.
     * A late first worker stays owned; only matched Binder death AND process absence clear the failure.
     * This is failure evidence, never proof that an unidentified process is absent.
     */
    synchronized boolean missingWorkerRetirementFailed(Epoch expected) {
        refresh();
        if (expected != epoch || !dispatched || worker != null || serviceRetired) return false;
        revoke(Cause.PROCESS_LOST); failed.add(Barrier.PROCESS); return true;
    }

    /** Positive pre-IDENTITY service/process absence observation (never elapsed time or timeout). */
    synchronized boolean serviceRetirementObserved(Epoch expected) {
        refresh();
        if (expected != epoch || !dispatched || worker != null || runClaimed || conflictingWorker
                || cause.get() == null) return false;
        serviceRetired = true; failed.remove(Barrier.PROCESS); return true;
    }

    synchronized boolean retirementFailed(Worker expected, Barrier barrier) {
        refresh();
        if (!matches(expected) || barrier == null || barrier == Barrier.NATIVE
                || (barrier == Barrier.WRITERS && (!runClaimed || writersRetired))
                || (barrier == Barrier.PROCESS && binderDead && processAbsent)) return false;
        revoke(Cause.PROCESS_LOST); failed.add(barrier); return true;
    }

    synchronized boolean nativeClearFailed(Cohort expected) {
        refresh();
        if (!matches(expected) || nativeCleared) return false;
        revoke(Cause.NATIVE_LOST); failed.add(Barrier.NATIVE); return true;
    }

    synchronized Snapshot snapshot() {
        final var observed = refresh();
        final var terminal = cause.get();
        final Retirement retirement;
        if (terminal == null) retirement = Retirement.ACTIVE;
        else if (conflictingWorker || !failed.isEmpty()) retirement = Retirement.BLOCKED;
        else if ((!dispatched || (worker != null && binderDead && processAbsent)
                || (worker == null && serviceRetired))
                && (!runClaimed || writersRetired) && (cohort == null || nativeCleared))
            retirement = Retirement.COMPLETE;
        else retirement = Retirement.STOPPING;
        return new Snapshot(terminal, retirement, observed, firstReady, wireTerminal, wire);
    }

    private I2pGenerationDeadlines.Snapshot refresh() {
        var observed = deadlines.observe();
        if (observed.reason != I2pGenerationDeadlines.Reason.ACTIVE) revoke(Cause.DEADLINE);
        final var iterator = sessions.keySet().iterator();
        while (iterator.hasNext()) {
            final var session = iterator.next();
            if (!session.attached && session.reattach != null
                    && observed.elapsedSinceStartMs - session.reattach.detachedElapsedMs >= 10000) {
                session.reattach = null;
                iterator.remove();
            }
        }
        if (sessions.isEmpty()) revoke(Cause.OWNER_LOST);
        discardInitial(observed);
        if (cause.get() != null) {
            observed = deadlines.cancel();
            for (final var session : sessions.keySet()) { session.visit = null; session.ready = null; }
        }
        return observed;
    }

    private void discardInitial(I2pGenerationDeadlines.Snapshot observed) {
        if (observed.discardPendingVisit) for (final var session : sessions.keySet())
            if (session.visit != null && session.visit.initial) session.visit = null;
    }
    private boolean attached(Session session) { return sessions.containsKey(session) && session.attached; }
    private boolean owned() {
        if (cause.get() != null) return false;
        for (final var session : sessions.keySet()) if (session.attached) return true;
        return false;
    }
    private boolean matches(Worker expected) { return expected != null && expected == worker && expected.owner == this; }
    private boolean matches(Cohort expected) { return expected != null && expected == cohort && expected.owner == this; }
    private boolean ready(Ready ready) {
        return ready != null && owned() && engineReady && attached(ready.session)
                && ready.session.ready == ready && ready.session.renderer == ready.renderer;
    }
}
