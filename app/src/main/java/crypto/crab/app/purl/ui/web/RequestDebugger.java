package crypto.crab.app.purl.ui.web;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * P-029: the viewer's request debugger. Paused checkpoints form one queue ordered by each
 * request's first pause, so STEP/DROP act on the oldest paused request, and a request that
 * reaches its next checkpoint regains its place in that order. A pause ends only by a decision (STEP, DROP, RUN, debug off)
 * or because its work stopped being current (reload, viewer pause or close): a paused request is
 * never sent or dropped by elapsed time. Waiting happens on request threads, never the UI thread.
 */
final class RequestDebugger {
    enum Decision { CONTINUE, DROP, UNAVAILABLE }

    /** Fixed eligibility at I2P work admission; never a resource, route or transport-pause grant. */
    static final class Admission {
        private final RequestDebugger debugger;
        private final Object epoch, context;
        private volatile boolean responseInspected;

        private Admission(final RequestDebugger debugger, final Object epoch, final Object context) {
            this.debugger = debugger; this.epoch = epoch; this.context = context;
        }
        Object context() { return context; }

        /** Remains true after revocation: original eligible work retains its admission/cleanup ownership. */
        boolean wasEligible() { return epoch != null; }
        boolean responseWasInspected() { return responseInspected; }
    }

    /** Called (on a request or UI thread) after the queue changed; the UI posts its own refresh. */
    interface Listener { void changed(); }

    /** One paused checkpoint, identified by its own object; {@code label} is for display only. */
    static final class Pause {
        final long request;
        final String label;
        /** True at checkpoints after the request was sent: DROP then only discards the response. */
        final boolean sent;
        final long pausedAt;
        final Admission admission;
        final DebugRequestDetails details;
        private final BooleanSupplier current;
        private Decision decision;

        private Pause(final long request, final String label, final boolean sent, final long pausedAt,
                      final BooleanSupplier current, final Admission admission, DebugRequestDetails details) {
            this.admission = admission;
            this.details = details;
            this.request = request;
            this.label = label;
            this.sent = sent;
            this.pausedAt = pausedAt;
            this.current = current;
        }

        /** Undecided and still owned by current work (invalidated pauses are leaving the queue). */
        private boolean live() { return decision == null && current.getAsBoolean(); }
    }

    private final Object lock = new Object();
    private final Map<Object, Long> requestOrder = new IdentityHashMap<>();
    private final List<Pause> paused = new ArrayList<>();
    private final Listener listener;
    private long nextRequest;
    private boolean pausing;
    private Object enabledEpoch;

    RequestDebugger(final Listener listener) { this.listener = Objects.requireNonNull(listener); }

    boolean isPausing() {
        synchronized (lock) { return pausing; }
    }

    /** Debug switch on: later checkpoints pause. Off: releases every paused request (as RUN). */
    void setPausing(final boolean enabled) {
        if (enabled) {
            synchronized (lock) {
                if (!pausing) enabledEpoch = new Object();
                pausing = true;
            }
            listener.changed();
        } else run();
    }

    /** Capture before the admitted request's first checkpoint or client/pool allocation. */
    Admission admit() { return admit(null); }
    Admission admit(Object context) {
        synchronized (lock) { return new Admission(this, enabledEpoch, context); }
    }
    boolean canPause(Admission admission) {
        synchronized (lock) { return admission != null && admission.debugger == this && admission.epoch != null
                && admission.epoch == enabledEpoch && pausing; }
    }

    /** I2P checkpoints use only their original admission, including response and redirect work. */
    Decision awaitAdmitted(final Admission admission, final String label, final boolean sent, final long now,
                           final BooleanSupplier current) throws InterruptedException {
        return awaitAdmitted(admission, label, sent, now, current, true);
    }

    Decision awaitAdmitted(final Admission admission, final String label, final boolean sent, final long now,
                           final BooleanSupplier current, final boolean pauseAvailable) throws InterruptedException {
        Objects.requireNonNull(admission);
        return await(admission, label, sent, now, current, admission, pauseAvailable, null);
    }

    /**
     * Blocks the calling request thread at a checkpoint while pausing is on. {@code owner}
     * identifies the request across its checkpoints; {@code sent} marks checkpoints after the request
     * was sent. Returns DROP when the work stops being current (the caller then fails the request).
     */
    Decision await(final Object owner, final String label, final boolean sent, final long now,
                   final BooleanSupplier current)
            throws InterruptedException {
        return await(owner, label, sent, now, current, null);
    }

    Decision await(Object owner, String label, boolean sent, long now, BooleanSupplier current,
                   DebugRequestDetails details) throws InterruptedException {
        return await(owner, label, sent, now, current, null, true, details);
    }

    private Decision await(final Object owner, final String label, final boolean sent, final long now,
                           final BooleanSupplier current, final Admission admission, final boolean pauseAvailable,
                           DebugRequestDetails details) throws InterruptedException {
        final Pause pause;
        synchronized (lock) {
            if (admission != null) {
                if (admission.debugger != this || !current.getAsBoolean()) return Decision.DROP;
                if (admission.epoch == null || admission.epoch != enabledEpoch) return Decision.CONTINUE;
            }
            if (!pausing) return Decision.CONTINUE;
            if (admission == null && !current.getAsBoolean()) return Decision.DROP;
            if (!pauseAvailable) return Decision.UNAVAILABLE;
            Long order = requestOrder.get(owner);
            if (order == null) {
                order = nextRequest++;
                requestOrder.put(owner, order);
            }
            pause = new Pause(order, label, sent, now, current, admission, details);
            if (admission != null && sent) admission.responseInspected = true;
            int index = 0;
            while (index < paused.size() && paused.get(index).request <= order) index++;
            paused.add(index, pause);
        }
        listener.changed();
        try {
            synchronized (lock) {
                while (pause.decision == null && current.getAsBoolean()) lock.wait();
                return pause.decision == Decision.CONTINUE && current.getAsBoolean() ? Decision.CONTINUE : Decision.DROP;
            }
        } finally {
            synchronized (lock) { paused.remove(pause); }
            listener.changed();
        }
    }

    /** The request has finished; its checkpoint order is no longer needed. */
    void forget(final Object owner) {
        synchronized (lock) { requestOrder.remove(owner); }
    }

    /** The oldest live paused checkpoint, or null. */
    Pause head() {
        synchronized (lock) {
            for (final var pause : paused) if (pause.live()) return pause;
            return null;
        }
    }

    /**
     * Read-only copy of the live paused checkpoints, oldest first, for display. Same lock and liveness rule as head() and
     * pendingCount(); it grants no decision, ownership or lifetime (the queue is already bounded by the logical request charges).
     */
    List<Pause> queue() {
        synchronized (lock) {
            final var copy = new ArrayList<Pause>(paused.size());
            for (final var pause : paused) if (pause.live()) copy.add(pause);
            return java.util.Collections.unmodifiableList(copy);
        }
    }

    int pendingCount() {
        synchronized (lock) {
            int count = 0;
            for (final var pause : paused) if (pause.live()) count++;
            return count;
        }
    }

    /** STEP: the oldest paused request continues. */
    boolean step() { return decideHead(Decision.CONTINUE) != null; }

    /** DROP: the oldest pause ends; before sending it prevents send, afterwards discards the response. */
    boolean drop() { return dropOldest() != null; }

    /** Select and drop atomically; return that exact pause for phase-accurate UI feedback. */
    Pause dropOldest() { return decideHead(Decision.DROP); }

    /** DROP for one specific pause (e.g. the one a prompt named); false if it already ended. */
    boolean drop(final Pause target) {
        synchronized (lock) {
            if (target == null || !target.live() || !paused.contains(target)) return false;
            target.decision = Decision.DROP;
            lock.notifyAll();
        }
        listener.changed();
        return true;
    }

    /** RUN: stop pausing and release every paused request. */
    void run() {
        synchronized (lock) {
            pausing = false;
            enabledEpoch = null;
            for (final var pause : paused) if (pause.decision == null) pause.decision = Decision.CONTINUE;
            lock.notifyAll();
        }
        listener.changed();
    }

    /** Lets paused requests recheck whether their work is still current (reload, pause, close). */
    void wake() {
        synchronized (lock) { lock.notifyAll(); }
    }

    boolean isPaused(final Pause target) {
        synchronized (lock) { return target != null && target.live() && paused.contains(target); }
    }

    private Pause decideHead(final Decision decision) {
        final Pause selected;
        synchronized (lock) {
            Pause head = null;
            for (final var pause : paused) if (pause.live()) { head = pause; break; }
            if (head == null) return null;
            selected = head;
            head.decision = decision;
            lock.notifyAll();
        }
        listener.changed();
        return selected;
    }
}
