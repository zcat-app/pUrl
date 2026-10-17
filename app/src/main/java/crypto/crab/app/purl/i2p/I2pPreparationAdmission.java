package crypto.crab.app.purl.i2p;

/** Exact parent-event bridge, not another generation or readiness owner. */
final class I2pPreparationAdmission {
    private final Object registration, network;
    private final long revision;
    private final I2pGenerationOwner owner;
    private volatile I2pParentAdmissionFacts.Fence fence;
    private volatile boolean configurationDetached;
    private volatile boolean hasAttached = true;
    private final java.util.IdentityHashMap<Owner, Boolean> owners = new java.util.IdentityHashMap<>();
    private final Owner initial;
    /** Process-local Activity identity/session association only; all collection mutation is on main.
     * Volatile identity/fence fields close request admission before actual renderer retirement.
     */
    static final class Owner {
        private final I2pGenerationOwner.Session session;
        private volatile Object activity;
        private volatile boolean closed, stopping, withdrawn;
        private I2pGenerationOwner.Reattach receipt;
        private Object stoppedActivity;
        private java.util.function.Consumer<I2pGenerationOwner.Snapshot> observer;
        private Object observerActivity;
        private Owner(I2pGenerationOwner.Session session, Object activity) {
            this.session = session; this.activity = activity;
        }
    }

    I2pPreparationAdmission(I2pParentAdmissionFacts.Snapshot captured, I2pGenerationOwner owner) {
        this(captured, owner, new Object()); // Existing initial-owner synthetic admission callers.
    }
    I2pPreparationAdmission(I2pParentAdmissionFacts.Snapshot captured, I2pGenerationOwner owner,
                            Object initialActivity) {
        if (captured == null || captured.refusal != I2pParentAdmissionFacts.Refusal.NONE
                || captured.fence == null || !captured.fence.isCurrent() || captured.network.token == null)
            throw new IllegalArgumentException("Current eligible parent facts required");
        this.registration = captured.registration; network = captured.network.token;
        revision = captured.revision; fence = captured.fence; this.owner = owner;
        initial = new Owner(owner.initialSession(), java.util.Objects.requireNonNull(initialActivity));
        owners.put(initial, Boolean.TRUE);
    }

    /** Consume all later negatives even when delivered after newer positives. No UI or I/O. */
    void accept(I2pParentAdmissionFacts.Snapshot event) {
        if (event == null || event.registration != registration || event.revision <= revision) return;
        if (event.network.token != network) { owner.networkChanged(event.network.token); return; }
        if (event.interactive != I2pParentAdmissionFacts.Signal.YES
                || event.unlocked != I2pParentAdmissionFacts.Signal.YES) {
            owner.revoke(event.unlocked == I2pParentAdmissionFacts.Signal.NO
                    ? I2pGenerationOwner.Cause.LOCKED : I2pGenerationOwner.Cause.BACKGROUND); return;
        }
        if (event.visibility == I2pParentAdmissionFacts.Visibility.UNOWNED
                || event.visibility == I2pParentAdmissionFacts.Visibility.UNKNOWN) {
            owner.revoke(I2pGenerationOwner.Cause.BACKGROUND); return;
        }
        if (event.network.internet != I2pParentAdmissionFacts.Signal.YES
                || event.network.validated != I2pParentAdmissionFacts.Signal.YES
                || event.network.unmetered != I2pParentAdmissionFacts.Signal.YES
                || event.network.unsuspended != I2pParentAdmissionFacts.Signal.YES
                || event.network.unblocked != I2pParentAdmissionFacts.Signal.YES
                || event.refusal == I2pParentAdmissionFacts.Refusal.OBSERVATION_FAILED) {
            owner.revoke(I2pGenerationOwner.Cause.NETWORK_CHANGED);
        }
        // CONFIGURATION_GAP is temporarily ineligible; only the existing owner may reattach.
        // Never adopt a positive fence here: reattach is the sole explicit continuity operation.
    }

    /** Called only from the exact actual configuration-stop callback BEFORE its facts publication.
     * Destination admission closes first; the existing owner starts its bounded detach clock here.
     * It does not infer a gap from arbitrary Activity pauses or a later UI snapshot.
     */
    I2pGenerationOwner.Reattach detachBeforeConfigurationStop(I2pParentAdmissionFacts.Snapshot event) {
        accept(event);
        if (configurationDetached || !current() || event == null || event.registration != registration
                || event.revision < revision || event.network.token != network
                || event.refusal != I2pParentAdmissionFacts.Refusal.NONE || owner.snapshot().cause != null) return null;
        return detach(initial);
    }

    /** Called only at the exact owning Activity's actual configuration-stop callback on main. */
    I2pGenerationOwner.Reattach detachAtConfigurationStop(I2pParentAdmissionFacts.Snapshot event) {
        accept(event);
        if (configurationDetached || event == null || event.registration != registration
                || event.revision <= revision || event.network.token != network) return null;
        if (owner.snapshot().cause != null) return null;
        return detach(initial);
    }

    /** Positive exact configuration detach fact, available before the deferred main-thread receipt. */
    boolean configurationGap() { return configurationDetached; }

    boolean current() {
        final var value = fence;
        return hasAttached && !configurationDetached && value != null && value.isCurrent();
    }

    boolean canReattach(I2pParentAdmissionFacts.Snapshot event) {
        accept(event);
        if (event == null || event.registration != registration || event.network.token != network
                || event.refusal != I2pParentAdmissionFacts.Refusal.NONE || event.fence == null
                || !event.fence.isCurrent() || owner.snapshot().cause != null) return false;
        return event.fence.isCurrent() && owner.snapshot().cause == null;
    }
    boolean reattachOwner(I2pParentAdmissionFacts.Snapshot event, I2pGenerationOwner.Reattach receipt, Object renderer) {
        return reattachOwner(initial, event, receipt, renderer);
    }

    Owner initialOwner() { return initial; }
    Object activity(Owner value) { return member(value) ? value.activity : null; }
    java.util.List<Owner> owners() { prune(); return new java.util.ArrayList<>(owners.keySet()); }
    Owner find(Object activity) {
        if (activity == null) return null;
        for (final var value : owners.keySet()) if (!value.closed && value.activity == activity) return value;
        return null;
    }
    Owner stoppedOwner(Object activity) {
        final var attached = find(activity);
        if (attached != null) return attached;
        for (final var value : owners.keySet()) if (!value.closed && value.stoppedActivity == activity) return value;
        return null;
    }
    void finishStop(Owner value, Object activity) {
        if (member(value) && value.stoppedActivity == activity) value.stoppedActivity = null;
    }
    private boolean member(Owner value) { return value != null && owners.containsKey(value) && !value.closed; }
    private boolean actor(Owner value, Object activity) {
        return member(value) && activity != null && value.activity == activity;
    }
    boolean attached(Owner value, Object activity) {
        return actor(value, activity) && !value.stopping && !value.withdrawn && value.receipt == null;
    }
    boolean current(Owner value, Object activity) {
        // No owner collection access on request threads. A stale Activity can never use a new one.
        return value != null && activity != null && !value.closed && !value.stopping && !value.withdrawn
                && value.activity == activity && current() && owner.isAttached(value.session, activity);
    }
    boolean compatible(I2pParentAdmissionFacts.Snapshot event, String host, int port) {
        accept(event); prune();
        return current() && event != null && event.registration == registration && event.network.token == network
                && event.refusal == I2pParentAdmissionFacts.Refusal.NONE && event.fence == fence
                && event.fence.isCurrent() && owner.snapshot().cause == null && owner.policy().admit(host, port) != null;
    }
    Owner join(I2pParentAdmissionFacts.Snapshot event, String host, int port, Object activity) {
        if (activity == null || find(activity) != null || !compatible(event, host, port)) return null;
        final var session = owner.join(activity);
        if (session == null) return null;
        final var value = new Owner(session, activity); owners.put(value, Boolean.TRUE); updateAttachment();
        return value;
    }
    boolean observe(Owner value, Object activity, java.util.function.Consumer<I2pGenerationOwner.Snapshot> observer) {
        if (!actor(value, activity) || value.stopping || value.receipt != null || observer == null) return false;
        value.observerActivity = activity; value.observer = observer; return true;
    }
    void removeObserver(Owner value, Object activity, java.util.function.Consumer<I2pGenerationOwner.Snapshot> observer) {
        if (actor(value, activity) && value.observerActivity == activity && value.observer == observer) {
            value.observer = null; value.observerActivity = null;
        }
    }
    void publish() {
        // Capture both callback and incarnation; one callback may close/recreate another owner.
        final var delivery = new java.util.ArrayList<Runnable>();
        for (final var value : owners()) {
            final var callback = value.observer; final var activity = value.observerActivity;
            if (callback != null) delivery.add(() -> {
                if (actor(value, activity) && !value.stopping && value.receipt == null
                        && value.observerActivity == activity && value.observer == callback)
                    try { callback.accept(owner.snapshot()); } catch (RuntimeException ignored) { /* Display confers no authority. */ }
            });
        }
        for (final var deliver : delivery) deliver.run();
    }
    /** Fence before actual onStop facts; close happens after the genuine background event latches. */
    boolean fenceStopping(Owner value, Object activity) {
        if (!attached(value, activity)) return false;
        value.stopping = true; value.observer = null; value.observerActivity = null; updateAttachment(); return true;
    }
    I2pGenerationOwner.Reattach detachBeforeConfigurationStop(Owner value, Object activity,
                                                              I2pParentAdmissionFacts.Snapshot event) {
        accept(event);
        if (!attached(value, activity) || !current() || event == null || event.registration != registration
                || event.network.token != network || event.refusal != I2pParentAdmissionFacts.Refusal.NONE
                || owner.snapshot().cause != null) return null;
        return detach(value);
    }
    private I2pGenerationOwner.Reattach detach(Owner value) {
        // The owner latch closes before reducer detach/callbacks. Other attached owners stay usable.
        value.stopping = true; updateAttachment();
        final var receipt = owner.detachForRecreation(value.session);
        value.stoppedActivity = value.activity; value.activity = null; value.observer = null; value.observerActivity = null;
        value.receipt = receipt; updateAttachment(); return receipt;
    }
    I2pGenerationOwner.Reattach receipt(Owner value) {
        prune(); return member(value) ? value.receipt : null;
    }
    boolean reattachOwner(Owner value, I2pParentAdmissionFacts.Snapshot event,
                          I2pGenerationOwner.Reattach receipt, Object activity) {
        prune();
        if (!member(value) || receipt == null || value.receipt != receipt || value.activity != null
                || activity == null || find(activity) != null || !canReattach(event)
                || owner.reattach(receipt, activity) == null) return false;
        value.activity = activity; value.receipt = null; value.stopping = false; value.stoppedActivity = null;
        fence = event.fence; updateAttachment();
        return event.fence.isCurrent() && owner.snapshot().cause == null;
    }
    boolean withdrawn(Owner value, Object activity) { return actor(value, activity) && value.withdrawn; }
    boolean cancelOwner(Owner value, Object activity) {
        if (!attached(value, activity)) return false;
        prune();
        boolean otherRetained = false;
        for (final var other : owners.keySet()) {
            if (other != value && !other.closed && !other.withdrawn && owner.retains(other.session)) otherRetained = true;
        }
        // Keep a read-only observer, not a session or route capability, for visible retirement UI.
        value.withdrawn = true; updateAttachment();
        if (!otherRetained) owner.revoke(I2pGenerationOwner.Cause.CANCEL);
        owner.closeSession(value.session); return true;
    }
    boolean close(Owner value, Object activity) {
        if (!actor(value, activity)) return false;
        value.closed = true; value.activity = null; value.receipt = null; value.stoppedActivity = null;
        value.observer = null; value.observerActivity = null; owners.remove(value); updateAttachment();
        owner.closeSession(value.session); return true;
    }
    private void prune() {
        final var it = owners.keySet().iterator();
        while (it.hasNext()) {
            final var value = it.next();
            if (value.receipt != null && !owner.retains(value.session)) {
                value.closed = true; value.receipt = null; value.stoppedActivity = null; value.observer = null;
                value.observerActivity = null; it.remove();
            }
        }
        updateAttachment();
    }
    private void updateAttachment() {
        boolean attached = false, detached = false;
        for (final var value : owners.keySet()) {
            if (!value.closed && !value.withdrawn && value.activity != null && !value.stopping) attached = true;
            if (!value.closed && value.receipt != null) detached = true;
        }
        hasAttached = attached; configurationDetached = !attached && detached;
    }

}
